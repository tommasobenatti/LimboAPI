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

package net.elytrium.limboapi.injection.packet;

import com.velocitypowered.proxy.protocol.ProtocolUtils;
import com.velocitypowered.proxy.protocol.netty.MinecraftCompressDecoder;
import com.velocitypowered.proxy.protocol.netty.MinecraftCompressorAndLengthEncoder;
import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;
import net.elytrium.commons.utils.reflection.ReflectionException;

/** Bind the proxy's codec once. CTD 4.4 uses Crumple, while 4.3 exposes velocity-native. */
public final class VelocityCompression {

  private static final MethodHandle CREATE;
  private static final MethodHandle ENCODER;
  private static final MethodHandle DECODER;

  static {
    try {
      MethodHandles.Lookup lookup = MethodHandles.publicLookup();
      Object factory;
      Class<?> factoryType;
      Class<?> crumple;
      try {
        crumple = Class.forName("io.papermc.crumple.Crumple");
      } catch (ClassNotFoundException legacy) {
        crumple = null;
      }

      if (crumple != null) {
        Object implementation = crumple.getMethod("compress").invoke(null);
        factory = implementation.getClass().getMethod("factory").invoke(implementation);
        factoryType = Class.forName("io.papermc.crumple.compression.CrumpleCompressorFactory");
      } else {
        Object loader = Class.forName("com.velocitypowered.natives.util.Natives").getField("compress").get(null);
        factory = loader.getClass().getMethod("get").invoke(loader);
        factoryType = Class.forName("com.velocitypowered.natives.compression.VelocityCompressorFactory");
      }
      var create = factoryType.getMethod("create", int.class);
      Class<?> compressor = create.getReturnType();
      CREATE = lookup.unreflect(create).bindTo(factory).asType(MethodType.methodType(Object.class, int.class));
      ENCODER = lookup.findConstructor(MinecraftCompressorAndLengthEncoder.class, MethodType.methodType(void.class, int.class, compressor))
          .asType(MethodType.methodType(MinecraftCompressorAndLengthEncoder.class, int.class, Object.class));
      DECODER = lookup.findConstructor(MinecraftCompressDecoder.class,
              MethodType.methodType(void.class, int.class, compressor, ProtocolUtils.Direction.class))
          .asType(MethodType.methodType(MinecraftCompressDecoder.class, int.class, Object.class, ProtocolUtils.Direction.class));
    } catch (ReflectiveOperationException exception) {
      throw new ReflectionException(exception);
    }
  }

  private VelocityCompression() {
  }

  public static MinecraftCompressorAndLengthEncoder encoder(int threshold, int level) {
    try {
      return (MinecraftCompressorAndLengthEncoder) ENCODER.invokeExact(threshold, (Object) CREATE.invokeExact(level));
    } catch (Throwable exception) {
      throw new ReflectionException(exception);
    }
  }

  public static MinecraftCompressDecoder decoder(int threshold, int level) {
    try {
      return (MinecraftCompressDecoder) DECODER.invokeExact(threshold, (Object) CREATE.invokeExact(level), ProtocolUtils.Direction.SERVERBOUND);
    } catch (Throwable exception) {
      throw new ReflectionException(exception);
    }
  }
}
