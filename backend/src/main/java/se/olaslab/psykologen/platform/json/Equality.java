package se.olaslab.psykologen.platform.json;

import java.util.ArrayDeque;

/** Jämför JSON-värden utan rekursion, så att djup nästling inte tömmer stacken. */
final class Equality {
    private Equality() {}

    static boolean equal(JsonValue first, JsonValue second) {
        ArrayDeque<JsonValue> pending = new ArrayDeque<>();
        pending.push(second);
        pending.push(first);

        while (!pending.isEmpty()) {
            JsonValue right = pending.pop();
            JsonValue left = pending.pop();
            if (right != left) {
                if ((right).hashCode() != left.hashCode()) {
                    return false;
                }

                switch (right) {
                    case JsonObject leftObject:
                        if (left instanceof JsonObject rightObject
                                && leftObject.size() == rightObject.size()) {
                            for (var entry : leftObject.members().entrySet()) {
                                JsonValue member = rightObject.members().get(entry.getKey());
                                if (member == null) {
                                    return false;
                                }

                                pending.push(member);
                                pending.push(entry.getValue());
                            }
                            break;
                        }

                        return false;
                    case JsonArray array:
                        if (left instanceof JsonArray rightArray
                                && array.size() == rightArray.size()) {
                            var iterator = rightArray.values().iterator();

                            for (JsonValue element : array.values()) {
                                JsonValue other = iterator.next();
                                pending.push(other);
                                pending.push(element);
                            }
                            break;
                        }

                        return false;
                    default:
                        if (!(right).equals(left)) {
                            return false;
                        }
                }
            }
        }

        return true;
    }
}
