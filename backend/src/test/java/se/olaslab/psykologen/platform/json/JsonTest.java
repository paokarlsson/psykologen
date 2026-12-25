package se.olaslab.psykologen.platform.json;

import static se.olaslab.psykologen.testing.Assertions.assertEquals;
import static se.olaslab.psykologen.testing.Assertions.assertThrows;
import static se.olaslab.psykologen.testing.Assertions.assertTrue;
import static se.olaslab.psykologen.testing.Suite.suite;
import static se.olaslab.psykologen.testing.Suite.test;

import se.olaslab.psykologen.testing.Suite;

public final class JsonTest {

    private JsonTest() {
    }

    public static Suite tests() {
        return suite("JsonTest",
                test("texterSomLasesOchSkrivsArLika", JsonTest::texterSomLasesOchSkrivsArLika),
                test("ogiltigJsonAvvisas", JsonTest::ogiltigJsonAvvisas),
                test("feletSagerVarDetAr", JsonTest::feletSagerVarDetAr),
                test("talJamforsEfterVarde", JsonTest::talJamforsEfterVarde),
                test("djupNastlingAvvisas", JsonTest::djupNastlingAvvisas));
    }

    static void texterSomLasesOchSkrivsArLika() {
        for (String text : new String[] {"[]", "{}", "[1,-2.5e3,true,false,null]", "{\"a\":[{\"b\":\"åäö\"}]}",
                "\"rad\\n\\\"citat\\\"\""}) {
            assertEquals(text, Json.write(Json.parse(text)));
        }
        assertEquals("\"å😀\"", Json.write(Json.parse("\"\\u00e5\\ud83d\\ude00\"")));
    }

    static void ogiltigJsonAvvisas() {
        for (String text : new String[] {"", "[1,]", "{\"a\":1,}", "{\"a\":1,\"a\":2}", "01", "1.", "+1", "NaN",
                "'a'", "[1] 2", "\"\t\"", "\"\\ud83d\"", "[1", "{a:1}"}) {
            assertThrows(JsonParseException.class, () -> Json.parse(text));
        }
    }

    static void feletSagerVarDetAr() {
        var fel = assertThrows(JsonParseException.class, () -> Json.parse("[1,\n 2}"));

        assertEquals(2L, fel.line());
        assertEquals(3L, fel.column());
        assertTrue(fel.description().startsWith("expected ',' or ']' but found '}'"), fel.description());
    }

    static void talJamforsEfterVarde() {
        assertEquals(Json.parse("1.0"), Json.parse("1"));
        assertEquals(Json.parse("1e2"), Json.parse("100"));
        assertEquals("1.0", Json.write(Json.parse("1.0")));
    }

    static void djupNastlingAvvisas() {
        int djup = JsonLimits.DEFAULT.maxDepth();

        Json.parse("[".repeat(djup) + "]".repeat(djup));
        assertThrows(JsonParseException.class, () -> Json.parse("[".repeat(djup + 1) + "]".repeat(djup + 1)));
    }
}
