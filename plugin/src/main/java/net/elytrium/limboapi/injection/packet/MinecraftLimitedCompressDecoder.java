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
 *
 * This file contains some parts of Velocity, licensed under the AGPLv3 License (AGPLv3).
 *
 * Copyright (C) 2018 Velocity Contributors
 *
 * This program is free software: you can redistribute it and/or modify
 * it under the terms of the GNU General Public License as published by
 * the Free Software Foundation, either version 3 of the License, or
 * (at your option) any later version.
 *
 * This program is distributed in the hope that it will be useful,
 * but WITHOUT ANY WARRANTY; without even the implied warranty of
 * MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
 * GNU General Public License for more details.
 *
 * You should have received a copy of the GNU General Public License
 * along with this program.  If not, see <https://www.gnu.org/licenses/>.
 */

package net.elytrium.limboapi.injection.packet;

import com.velocitypowered.proxy.protocol.ProtocolUtils;
import com.velocitypowered.proxy.protocol.netty.MinecraftCompressDecoder;
import io.netty.buffer.ByteBuf;
import io.netty.channel.ChannelHandlerContext;
import io.netty.channel.ChannelInboundHandlerAdapter;
import net.elytrium.limboapi.Settings;

public class MinecraftLimitedCompressDecoder extends ChannelInboundHandlerAdapter implements LimboCompressDecoder {

  private final int threshold;
  private final MinecraftCompressDecoder decoder;
  private int uncompressedCap = Settings.IMP.MAIN.MAX_PACKET_LENGTH_TO_SUPPRESS_IT;

  public MinecraftLimitedCompressDecoder(int threshold, int level) {
    this.threshold = threshold;
    this.decoder = VelocityCompression.decoder(threshold, level);
  }

  @Override
  public void channelRead(ChannelHandlerContext ctx, Object message) throws Exception {
    if (message instanceof ByteBuf in) {
      int claimedSize;
      try {
        claimedSize = ProtocolUtils.readVarInt(in.duplicate());
      } catch (RuntimeException exception) {
        in.release();
        throw exception;
      }
      if (claimedSize < 0 || claimedSize > Settings.IMP.MAIN.MAX_SINGLE_GENERIC_PACKET_LENGTH) {
        in.release();
        ctx.close();
        return;
      }
      if (claimedSize != 0 && (claimedSize < this.threshold || claimedSize > this.uncompressedCap)) {
        in.release();
        return;
      }
    }
    // Velocity owns the buffer here and handles native buffer preferences and decompression validation.
    this.decoder.channelRead(ctx, message);
  }

  @Override
  public void handlerRemoved(ChannelHandlerContext ctx) {
    this.decoder.handlerRemoved(ctx);
  }

  public void setUncompressedCap(int uncompressedCap) {
    this.uncompressedCap = uncompressedCap;
  }
}
