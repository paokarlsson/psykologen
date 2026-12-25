package se.olaslab.psykologen.testing;

import java.util.List;

/** En namngiven grupp tester, med valfri kod som körs en gång före och en gång efter dem. */
public record Suite(String name, List<Test> tests, Body before, Body after) {

    /** Ett test eller en uppstart. Får kasta vad som helst. */
    @FunctionalInterface
    public interface Body {
        void run() throws Exception;
    }

    public record Test(String name, Body body) {
    }

    public static Suite suite(String name, Test... tests) {
        return new Suite(name, List.of(tests), () -> { }, () -> { });
    }

    public static Test test(String name, Body body) {
        return new Test(name, body);
    }

    public Suite beforeAll(Body body) {
        return new Suite(name, tests, body, after);
    }

    public Suite afterAll(Body body) {
        return new Suite(name, tests, before, body);
    }
}
