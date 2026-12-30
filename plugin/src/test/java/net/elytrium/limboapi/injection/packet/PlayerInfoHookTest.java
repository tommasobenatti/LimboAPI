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

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.velocitypowered.api.util.GameProfile;
import com.velocitypowered.proxy.connection.backend.BackendPlaySessionHandler;
import com.velocitypowered.proxy.connection.backend.VelocityServerConnection;
import com.velocitypowered.proxy.connection.client.ConnectedPlayer;
import com.velocitypowered.proxy.protocol.packet.UpsertPlayerInfoPacket.Entry;
import java.util.List;
import java.util.UUID;
import net.elytrium.limboapi.LimboAPI;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class PlayerInfoHookTest {

  private final LimboAPI plugin = mock(LimboAPI.class);
  private final ConnectedPlayer player = mock(ConnectedPlayer.class);
  private final BackendPlaySessionHandler handler = mock(BackendPlaySessionHandler.class);
  private final UUID playerId = UUID.randomUUID();
  private final UpsertPlayerInfoHook packet = new UpsertPlayerInfoHook(this.plugin);
  private final Entry ownEntry = new Entry(this.playerId);
  private final Entry otherEntry = new Entry(UUID.randomUUID());

  @BeforeEach
  void prepareBackendPacket() throws ReflectiveOperationException {
    VelocityServerConnection backend = mock(VelocityServerConnection.class);
    when(backend.getPlayer()).thenReturn(this.player);
    var connection = BackendPlaySessionHandler.class.getDeclaredField("serverConn");
    connection.setAccessible(true);
    connection.set(this.handler, backend);
    when(this.player.getUniqueId()).thenReturn(this.playerId);
    when(this.plugin.getInitialID(this.player)).thenCallRealMethod();
    this.ownEntry.setProfile(new GameProfile(this.playerId, "Smoke", List.of()));
    this.ownEntry.setShowHat(true);
    this.packet.getEntries().add(this.ownEntry);
    this.packet.getEntries().add(this.otherEntry);
  }

  @Test
  void missingLoginMappingLeavesTheBackendProfileIntact() {
    this.packet.handle(this.handler);
    assertSame(this.ownEntry, this.packet.getEntries().getFirst());
    assertSame(this.otherEntry, this.packet.getEntries().getLast());
  }

  @Test
  void rewritesOnlyThePlayersOwnProfileAndPreservesTheHatFlag() {
    UUID loginId = UUID.randomUUID();
    LimboAPI.INITIAL_ID.put(this.player, loginId);
    try {
      this.packet.handle(this.handler);
      Entry rewritten = this.packet.getEntries().getFirst();
      assertEquals(loginId, rewritten.getProfileId());
      assertEquals(loginId, rewritten.getProfile().getId());
      assertTrue(rewritten.isShowHat());
      assertSame(this.otherEntry, this.packet.getEntries().getLast());
    } finally {
      LimboAPI.INITIAL_ID.remove(this.player);
    }
  }
}
