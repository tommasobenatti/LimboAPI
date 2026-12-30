/*
 * Copyright (C) 2021 - 2025 Elytrium
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU Affero General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU Affero General Public License for more details.
 *
 * You should have received a copy of the GNU Affero General Public License
 * along with this program.  If not, see <http://www.gnu.org/licenses/>.
 */

package net.elytrium.fastprepare;

import com.velocitypowered.api.network.ProtocolVersion;
import com.velocitypowered.api.proxy.Player;
import com.velocitypowered.proxy.connection.MinecraftConnection;
import com.velocitypowered.proxy.network.Connections;
import com.velocitypowered.proxy.protocol.MinecraftPacket;
import com.velocitypowered.proxy.protocol.ProtocolUtils;
import com.velocitypowered.proxy.protocol.StateRegistry;
import com.velocitypowered.proxy.protocol.netty.MinecraftCompressorAndLengthEncoder;
import io.netty.buffer.ByteBuf;
import io.netty.buffer.ByteBufAllocator;
import io.netty.buffer.UnpooledByteBufAllocator;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelPipeline;
import io.netty.util.ReferenceCounted;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import java.util.Collection;
import java.util.Collections;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import net.elytrium.commons.utils.reflection.ReflectionException;
import net.elytrium.fastprepare.dummy.DummyChannelHandlerContext;
import net.elytrium.fastprepare.handler.CompressionEventHandler;
import net.elytrium.fastprepare.handler.PreparedPacketEncoder;
import net.elytrium.limboapi.injection.packet.VelocityCompression;
import net.elytrium.limboapi.protocol.LimboProtocol;

/** Adapted from Elytrium FastPrepareAPI 1.0.13 (521e4eb) for the proxy's current compression API. */
public class PreparedPacketFactory {

  public static final String PREPARED_ENCODER = "fastprepare-encoder";
  public static final String COMPRESSION_HANDLER = "fastprepare-compression-handler";
  private static final MethodHandle HANDLE_COMPRESSED;
  private static final MethodHandle ALLOCATE_COMPRESSED;

  private final Set<StateRegistry> stateRegistries = ConcurrentHashMap.newKeySet();
  private final PreparedPacketConstructor constructor;
  private final Map<Thread, Compressor> compressionEncoders = new ConcurrentHashMap<>();
  private final boolean releaseReferenceCounted;
  private final ByteBufAllocator preparedPacketAllocator;
  private final ChannelHandlerContext dummyContext;
  private boolean enableCompression;
  private int compressionThreshold;
  private volatile int compressionLevel;
  private boolean compatibilityMode;
  private boolean saveUncompressed;

  static {
    try {
      HANDLE_COMPRESSED = MethodHandles.privateLookupIn(MinecraftCompressorAndLengthEncoder.class, MethodHandles.lookup())
          .findVirtual(MinecraftCompressorAndLengthEncoder.class, "encode",
              MethodType.methodType(void.class, ChannelHandlerContext.class, ByteBuf.class, ByteBuf.class));
      ALLOCATE_COMPRESSED = MethodHandles.privateLookupIn(MinecraftCompressorAndLengthEncoder.class, MethodHandles.lookup())
          .findVirtual(MinecraftCompressorAndLengthEncoder.class, "allocateBuffer",
              MethodType.methodType(ByteBuf.class, ChannelHandlerContext.class, ByteBuf.class, boolean.class));
    } catch (NoSuchMethodException | IllegalAccessException e) {
      throw new ReflectionException(e);
    }
  }

  public PreparedPacketFactory(PreparedPacketConstructor constructor, StateRegistry stateRegistry, boolean enableCompression,
                               int compressionLevel, int compressionThreshold, boolean saveUncompressed,
                               boolean releaseReferenceCounted, boolean compatibilityMode) {
    this(constructor, stateRegistry, enableCompression, compressionLevel, compressionThreshold, saveUncompressed, releaseReferenceCounted,
        compatibilityMode, UnpooledByteBufAllocator.DEFAULT);
  }

  public PreparedPacketFactory(PreparedPacketConstructor constructor, StateRegistry stateRegistry, boolean enableCompression,
                               int compressionLevel, int compressionThreshold, boolean saveUncompressed, boolean releaseReferenceCounted,
                               boolean compatibilityMode, ByteBufAllocator preparedPacketAllocator) {
    this(constructor, Collections.singleton(stateRegistry), enableCompression, compressionLevel, compressionThreshold, saveUncompressed,
        releaseReferenceCounted, compatibilityMode, preparedPacketAllocator);
  }

  public PreparedPacketFactory(PreparedPacketConstructor constructor, Collection<StateRegistry> stateRegistries, boolean enableCompression,
                               int compressionLevel, int compressionThreshold, boolean saveUncompressed, boolean releaseReferenceCounted,
                               boolean compatibilityMode, ByteBufAllocator preparedPacketAllocator) {
    this.constructor = constructor;
    this.stateRegistries.addAll(stateRegistries);
    this.updateCompressor(enableCompression, compressionLevel, compressionThreshold, saveUncompressed, compatibilityMode);
    this.releaseReferenceCounted = releaseReferenceCounted;
    this.preparedPacketAllocator = preparedPacketAllocator;
    this.dummyContext = new DummyChannelHandlerContext(preparedPacketAllocator);
  }

  public void updateCompressor(boolean enableCompression, int compressionLevel,
                               int compressionThreshold, boolean saveUncompressed,
                               boolean compatibilityMode) {
    this.enableCompression = enableCompression;
    this.compressionLevel = compressionLevel;
    this.compressionThreshold = compressionThreshold;
    this.saveUncompressed = saveUncompressed && enableCompression;
    this.compatibilityMode = compatibilityMode;
  }

  public void releaseThread(Thread thread) {
    Compressor compressor = this.compressionEncoders.remove(thread);
    if (compressor != null) {
      compressor.encoder().handlerRemoved(this.dummyContext);
    }
  }

  private record Compressor(int level, MinecraftCompressorAndLengthEncoder encoder) {
  }

  private MinecraftCompressorAndLengthEncoder getThreadLocalCompressionEncoder() {
    // Replace stale encoders on their owning thread, never while another thread is compressing.
    Thread thread = Thread.currentThread();
    int level = this.compressionLevel;
    Compressor compressor = this.compressionEncoders.get(thread);
    if (compressor == null || compressor.level() != level) {
      this.releaseThread(thread);
      this.compressionEncoders.keySet().stream().filter(key -> !key.isAlive()).forEach(this::releaseThread);
      compressor = new Compressor(level, VelocityCompression.encoder(this.compressionThreshold, level));
      this.compressionEncoders.put(thread, compressor);
    }
    MinecraftCompressorAndLengthEncoder encoder = compressor.encoder();
    encoder.setThreshold(this.compressionThreshold);
    return encoder;
  }

  public PreparedPacket createPreparedPacket(ProtocolVersion minVersion, ProtocolVersion maxVersion) {
    return this.constructor.construct(minVersion, maxVersion, this);
  }

  @SuppressWarnings("unchecked")
  public void encodeId(MinecraftPacket packet, ByteBuf out, ProtocolVersion version) {
    try {
      int packetId = Integer.MIN_VALUE;
      for (StateRegistry stateRegistry : this.stateRegistries) {
        StateRegistry.PacketRegistry registry = (StateRegistry.PacketRegistry) LimboProtocol.CLIENTBOUND_REGISTRY_GETTER.invokeExact(stateRegistry);
        var versions = (Map<ProtocolVersion, StateRegistry.PacketRegistry.ProtocolRegistry>) LimboProtocol.VERSIONS_GETTER.invokeExact(registry);
        var protocolRegistry = versions.get(version);
        if (protocolRegistry != null && protocolRegistry.containsPacket(packet)) {
          packetId = protocolRegistry.getPacketId(packet);
        }
        if (packetId != Integer.MIN_VALUE) {
          break;
        }
      }

      if (packetId == Integer.MIN_VALUE) {
        throw new IllegalArgumentException(String.format(
            "Unable to find id for packet of type %s in clientbound protocol %s.", packet.getClass().getName(), version));
      }

      ProtocolUtils.writeVarInt(out, packetId);
      packet.encode(out, ProtocolUtils.Direction.CLIENTBOUND, version);
    } catch (Throwable e) {
      throw new ReflectionException(e);
    }
  }

  public ByteBuf compress(ByteBuf packetData, boolean enableCompression) {
    ByteBuf networkPacket = null;

    try {
      if (enableCompression) {
        MinecraftCompressorAndLengthEncoder encoder = this.getThreadLocalCompressionEncoder();
        networkPacket = (ByteBuf) ALLOCATE_COMPRESSED.invokeExact(encoder, this.dummyContext, packetData, false);
        HANDLE_COMPRESSED.invokeExact(encoder, this.dummyContext, packetData, networkPacket);
      } else {
        int capacity = ProtocolUtils.varIntBytes(packetData.readableBytes()) + packetData.readableBytes();
        networkPacket = this.preparedPacketAllocator.ioBuffer(capacity);
        ProtocolUtils.writeVarInt(networkPacket, packetData.readableBytes());
        networkPacket.writeBytes(packetData);
      }
    } catch (Throwable e) {
      if (networkPacket != null) {
        networkPacket.release();
      }
      throw new ReflectionException(e);
    } finally {
      packetData.release();
    }
    return networkPacket;
  }

  public ByteBuf encodeSingle(MinecraftPacket packet, ProtocolVersion version) {
    return this.encodeSingle(packet, version, this.enableCompression);
  }

  public ByteBuf encodeSingle(MinecraftPacket packet, ProtocolVersion version, ByteBufAllocator alloc) {
    return this.encodeSingle(packet, version, this.enableCompression, this.releaseReferenceCounted, alloc);
  }

  public ByteBuf encodeSingle(MinecraftPacket packet, ProtocolVersion version, boolean enableCompression) {
    return this.encodeSingle(packet, version, enableCompression, this.releaseReferenceCounted, this.preparedPacketAllocator);
  }

  public ByteBuf encodeSingle(MinecraftPacket packet, ProtocolVersion version, boolean enableCompression, boolean releaseReferenceCounted) {
    return this.encodeSingle(packet, version, enableCompression, releaseReferenceCounted, this.preparedPacketAllocator);
  }

  public ByteBuf encodeSingle(MinecraftPacket packet, ProtocolVersion version, boolean enableCompression, ByteBufAllocator alloc) {
    return this.encodeSingle(packet, version, enableCompression, this.releaseReferenceCounted, alloc);
  }

  public ByteBuf encodeSingle(MinecraftPacket packet, ProtocolVersion version, boolean enableCompression, boolean releaseReferenceCounted,
                              ByteBufAllocator alloc) {
    ByteBuf packetData = alloc.ioBuffer();
    try {
      this.encodeId(packet, packetData, version);
    } catch (RuntimeException | Error exception) {
      packetData.release();
      throw exception;
    } finally {
      if (releaseReferenceCounted && packet instanceof ReferenceCounted referenceCounted) {
        referenceCounted.release();
      }
    }

    return this.compress(packetData, version.compareTo(ProtocolVersion.MINECRAFT_1_8) >= 0 && enableCompression);
  }

  public void inject(Player player, MinecraftConnection connection, ChannelPipeline pipeline) {
    this.inject(player.isOnlineMode(), connection, pipeline);
  }

  public void inject(boolean onlineMode, MinecraftConnection connection, ChannelPipeline pipeline) {
    pipeline.addAfter(Connections.MINECRAFT_ENCODER, PREPARED_ENCODER,
        new PreparedPacketEncoder(this, connection.getProtocolVersion(), onlineMode));
    pipeline.addFirst(COMPRESSION_HANDLER, new CompressionEventHandler(this));
  }

  public void setShouldSendUncompressed(ChannelPipeline pipeline, boolean shouldSendUncompressed) {
    pipeline.get(PreparedPacketEncoder.class).setShouldSendUncompressed(shouldSendUncompressed);
  }

  public void deject(ChannelPipeline pipeline) {
    if (pipeline.names().contains(PREPARED_ENCODER)) {
      pipeline.remove(PreparedPacketEncoder.class);
      pipeline.remove(CompressionEventHandler.class);
    }
  }

  public boolean isCompressionEnabled() {
    return this.enableCompression;
  }

  public boolean isCompatibilityMode() {
    return this.compatibilityMode;
  }

  public boolean shouldSaveUncompressed() {
    return this.saveUncompressed;
  }

  public boolean shouldReleaseReferenceCounted() {
    return this.releaseReferenceCounted;
  }

  public ByteBufAllocator getPreparedPacketAllocator() {
    return this.preparedPacketAllocator;
  }

  public void addStateRegistry(StateRegistry stateRegistry) {
    this.stateRegistries.add(stateRegistry);
  }
}
