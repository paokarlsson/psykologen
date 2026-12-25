package se.olaslab.psykologen.platform.json.codec;

import se.olaslab.psykologen.platform.json.JsonArray;
import se.olaslab.psykologen.platform.json.JsonValue;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** Codec för listor. */
final class ListCodec<E> extends JsonCodec<List<E>> {
    private final JsonCodec<E> element;

    ListCodec(JsonCodec<E> element) {
        this.element = element;
    }

    List<E> decodeAt(JsonValue value, Path path, Decoding decoding) {
        if (!(value instanceof JsonArray array)) {
            decoding.report(path, Messages.expected("array", value));
            return null;
        }

        if (!decoding.enter(path)) {
            return null;
        }

        int count = decoding.count();
        var values = array.values();
        List<E> decoded = new ArrayList<>(values.size());

        for (int i = 0; i < values.size(); i++) {
            decoded.add(element.decodeAt(values.get(i), path.element(i), decoding));
        }

        decoding.exit();
        return decoding.count() == count ? Collections.unmodifiableList(decoded) : null;
    }

    JsonValue encodeAt(List<E> values, Path path, Encoding encoding) {
        if (values == null) {
            throw Encoding.nullValue(path);
        }

        encoding.enter(path);
        List<JsonValue> encoded = new ArrayList<>(values.size());
        int index = 0;

        for (var value : values) {
            encoded.add(element.encodeAt(value, path.element(index++), encoding));
        }

        encoding.exit();
        return JsonArray.copyOf(encoded);
    }
}
