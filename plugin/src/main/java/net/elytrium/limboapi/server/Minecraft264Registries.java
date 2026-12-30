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

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.google.gson.JsonPrimitive;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import net.elytrium.limboapi.LimboAPI;
import net.kyori.adventure.nbt.BinaryTag;
import net.kyori.adventure.nbt.ByteBinaryTag;
import net.kyori.adventure.nbt.CompoundBinaryTag;
import net.kyori.adventure.nbt.DoubleBinaryTag;
import net.kyori.adventure.nbt.ListBinaryTag;
import net.kyori.adventure.nbt.StringBinaryTag;

final class Minecraft264Registries {

  private static final Map<String, Map<String, BinaryTag>> REGISTRIES = load();

  private Minecraft264Registries() {
  }

  static Map<String, Map<String, BinaryTag>> get() {
    return REGISTRIES;
  }

  private static Map<String, Map<String, BinaryTag>> load() {
    Map<String, Map<String, BinaryTag>> registries = new LinkedHashMap<>();
    try (InputStreamReader reader = new InputStreamReader(
        Objects.requireNonNull(LimboAPI.class.getResourceAsStream("/mapping/registries_26_4.json")), StandardCharsets.UTF_8)) {
      JsonObject data = JsonParser.parseReader(reader).getAsJsonObject();
      data.entrySet().forEach(registry -> {
        Map<String, BinaryTag> entries = new LinkedHashMap<>();
        registry.getValue().getAsJsonObject().entrySet().forEach(entry -> entries.put(entry.getKey(), toTag(entry.getValue())));
        registries.put(registry.getKey(), entries);
      });
    } catch (IOException exception) {
      throw new UncheckedIOException(exception);
    }
    return registries;
  }

  private static BinaryTag toTag(JsonElement element) {
    if (element.isJsonObject()) {
      CompoundBinaryTag.Builder compound = CompoundBinaryTag.builder();
      element.getAsJsonObject().entrySet().forEach(entry -> compound.put(entry.getKey(), toTag(entry.getValue())));
      return compound.build();
    }
    if (element.isJsonArray()) {
      List<BinaryTag> tags = new ArrayList<>();
      element.getAsJsonArray().forEach(value -> tags.add(toTag(value)));
      return ListBinaryTag.from(tags);
    }

    JsonPrimitive primitive = element.getAsJsonPrimitive();
    if (primitive.isBoolean()) {
      return ByteBinaryTag.byteBinaryTag((byte) (primitive.getAsBoolean() ? 1 : 0));
    }
    if (primitive.isNumber()) {
      return DoubleBinaryTag.doubleBinaryTag(primitive.getAsDouble());
    }
    return StringBinaryTag.stringBinaryTag(primitive.getAsString());
  }
}
