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

package net.elytrium.limboapi.server;

import static org.junit.jupiter.api.Assertions.assertAll;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertSame;

import com.velocitypowered.api.network.ProtocolVersion;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import net.elytrium.limboapi.api.chunk.BlockEntityVersion;
import net.elytrium.limboapi.api.material.WorldVersion;
import net.elytrium.limboapi.server.item.SimpleItemComponentManager;
import net.elytrium.limboapi.server.world.SimpleBlock;
import net.elytrium.limboapi.server.world.SimpleBlockEntity;
import net.elytrium.limboapi.server.world.SimpleItem;
import net.elytrium.limboapi.server.world.SimpleTagManager;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

class MappingInitializationTest {

  @BeforeAll
  static void loadMappings() {
    SimpleBlock.init();
    SimpleBlockEntity.init();
    SimpleItem.init();
    SimpleTagManager.init();
  }

  @Test
  void everySupportedProtocolHasWorldAndBlockEntityMappings() {
    for (ProtocolVersion version : ProtocolVersion.SUPPORTED_VERSIONS) {
      assertNotNull(WorldVersion.from(version), version::name);
      assertNotNull(BlockEntityVersion.from(version), version::name);
    }
  }

  @Test
  void minecraft2641UsesTheVerified264Registries() {
    ProtocolVersion patch = ProtocolVersion.getProtocolVersion(779);
    if (patch.isSupported()) {
      assertSame(WorldVersion.MINECRAFT_26_4, WorldVersion.from(patch));
      assertSame(BlockEntityVersion.MINECRAFT_26_4, BlockEntityVersion.from(patch));
      assertEquals(6, new SimpleItemComponentManager().getId("minecraft:custom_name", patch));
      assertEquals(615, SimpleItem.fromModernID("minecraft:packed_ice_bricks").getID(patch));
      assertEquals(SimpleBlockEntity.fromModernID("minecraft:chest").getID(ProtocolVersion.getProtocolVersion(778)),
          SimpleBlockEntity.fromModernID("minecraft:chest").getID(patch));
      assertSame(SimpleTagManager.getUpdateTagsPacket(ProtocolVersion.getProtocolVersion(778)), SimpleTagManager.getUpdateTagsPacket(patch));
      String trapdoor = "minecraft:waxed_weathered_copper_trapdoor[facing=south,half=top,open=true,powered=false,waterlogged=false]";
      assertEquals(34845, Short.toUnsignedInt(SimpleBlock.fromModernID(trapdoor).getBlockStateID(patch)));
    }
  }

  @Test
  void initializesActualMappingResourcesWithProxyGson() {
    ProtocolVersion version = ProtocolVersion.MINECRAFT_1_20_5;
    ProtocolVersion minecraft264 = ProtocolVersion.getProtocolVersion(778);
    assertAll("Mapping registry startup",
        () -> {
          SimpleItemComponentManager components = new SimpleItemComponentManager();
          assertEquals(5, components.getId("minecraft:custom_name", version));
          assertEquals(0, components.getId("minecraft:custom_data", version));
          if (minecraft264.isSupported()) {
            assertEquals(6, components.getId("minecraft:custom_name", minecraft264));
          }
        },
        () -> {
          assertEquals(1, SimpleBlock.fromModernID("minecraft:stone").getBlockID(version));
          assertEquals(SimpleBlock.fromModernID("minecraft:oak_log", Map.of("axis", "y")).getID(version),
              SimpleBlock.fromModernID("minecraft:oak_log").getID(version));
          String trapdoor = "minecraft:waxed_weathered_copper_trapdoor[facing=south,half=top,open=true,powered=false,waterlogged=false]";
          assertEquals(32768, Short.toUnsignedInt(SimpleBlock.fromModernID(trapdoor).getBlockStateID(ProtocolVersion.MINECRAFT_26_3)));
          if (minecraft264.isSupported()) {
            assertEquals(34845, Short.toUnsignedInt(SimpleBlock.fromModernID(trapdoor).getBlockStateID(minecraft264)));
          }
        },
        () -> {
          SimpleItem stone = SimpleItem.fromModernID("minecraft:stone");
          assertEquals(1, stone.getID(version));
          assertSame(stone, SimpleItem.fromLegacyID(1));
          if (minecraft264.isSupported()) {
            assertEquals(615, SimpleItem.fromModernID("minecraft:packed_ice_bricks").getID(minecraft264));
          }
        },
        () -> {
          assertEquals(1, SimpleBlockEntity.fromModernID("minecraft:chest").getID(version));
        },
        () -> {
          Map<String, Map<String, int[]>> tags = SimpleTagManager.getUpdateTagsPacket(version).toVelocityTags();
          assertEquals(List.of("minecraft:block", "minecraft:entity_type", "minecraft:fluid", "minecraft:game_event", "minecraft:item"),
              new ArrayList<>(tags.keySet()));
          assertEquals("minecraft:acacia_logs", tags.get("minecraft:block").keySet().iterator().next());
          assertArrayEquals(new int[] {3, 4}, tags.get("minecraft:fluid").get("minecraft:lava"));
          assertFalse(tags.get("minecraft:item").isEmpty());
          if (minecraft264.isSupported()) {
            Map<String, Map<String, int[]>> modernTags = SimpleTagManager.getUpdateTagsPacket(minecraft264).toVelocityTags();
            assertArrayEquals(new int[] {2}, modernTags.get("minecraft:fluid").get("minecraft:lava"));
          }
        });
  }
}
