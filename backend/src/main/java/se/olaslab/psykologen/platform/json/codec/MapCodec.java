package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonObject;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/** Codec för mappar med strängar som nycklar. */
final class MapCodec<V> extends JsonCodec<Map<String, V>> {
    private final JsonCodec<V> value;

    MapCodec(JsonCodec<V> value) {
        this.value = value;
    }

    Map<String, V> decodeAt(JsonValue value, Path path, Decoding decoding) {
        if (!(value instanceof JsonObject object)) {
            decoding.report(path, Messages.expected("object", value));
            return null;
        }

        if (!decoding.enter(path)) {
            return null;
        }

        int count = decoding.count();
        LinkedHashMap<String, V> map = LinkedHashMap.newLinkedHashMap(object.size());

        for (var entry : object.members().entrySet()) {
            map.put(
                    entry.getKey(),
                    this.value.decodeAt(entry.getValue(), path.key(entry.getKey()), decoding));
        }

        decoding.exit();
        return decoding.count() == count ? Collections.unmodifiableSequencedMap(map) : null;
    }

    JsonValue encodeAt(Map<String, V> map, Path path, Encoding encoding) {
        if (map == null) {
            throw Encoding.nullValue(path);
        }

        encoding.enter(path);
        JsonObject.Builder builder = JsonObject.builder();

        for (var entry : map.entrySet()) {
            String key = entry.getKey();
            if (key == null) {
                throw Encoding.fail(path, "the map has a null key");
            }

            Path entryPath = path.key(key);
            JsonValue encodeAt = value.encodeAt(entry.getValue(), entryPath, encoding);

            try {
                builder.put(key, encodeAt);
            } catch (IllegalArgumentException e) {
                throw Encoding.fail(entryPath, "invalid member name: " + Messages.describe(e));
            }
        }

        encoding.exit();
        return builder.build();
    }
}
