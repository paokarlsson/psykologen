package se.olaslab.psykologen.platform.web;

import static se.olaslab.psykologen.testing.Assertions.assertEquals;
import static se.olaslab.psykologen.testing.Assertions.assertTrue;
import static se.olaslab.psykologen.testing.Suite.suite;
import static se.olaslab.psykologen.testing.Suite.test;

import java.io.IOException;
import java.net.Socket;
import java.nio.charset.StandardCharsets;

import se.olaslab.psykologen.platform.http.HttpServer;
import se.olaslab.psykologen.platform.http.HttpServerOptions;
import se.olaslab.psykologen.platform.http.Response;
import se.olaslab.psykologen.testing.Suite;

public final class RouterTest {

    private RouterTest() {
    }

    public static Suite tests() {
        return suite("RouterTest",
                test("vagOchMetodAvgorHanteraren", RouterTest::vagOchMetodAvgorHanteraren),
                test("headSvararUtanKropp", RouterTest::headSvararUtanKropp),
                test("undantagBlirFelsvarUtanDetaljer", RouterTest::undantagBlirFelsvarUtanDetaljer),
                test("tvetydigaVagarAvvisas", RouterTest::tvetydigaVagarAvvisas),
                test("tvetydigaAnropAvvisas", RouterTest::tvetydigaAnropAvvisas),
                test("kroppIBitarLases", RouterTest::kroppIBitarLases));
    }

    static void vagOchMetodAvgorHanteraren() throws IOException {
        assertTrue(send("GET /hej HTTP/1.1\r\nHost: a\r\n\r\n").endsWith("\r\n\r\nhej"));
        assertEquals(404, status("GET /nej HTTP/1.1\r\nHost: a\r\n\r\n"));

        String svar = send("POST /hej HTTP/1.1\r\nHost: a\r\nContent-Length: 0\r\n\r\n");
        assertTrue(svar.startsWith("HTTP/1.1 405 "), svar);
        assertTrue(svar.contains("\r\nAllow: GET, HEAD, OPTIONS\r\n"), svar);
    }

    static void headSvararUtanKropp() throws IOException {
        String svar = send("HEAD /hej HTTP/1.1\r\nHost: a\r\n\r\n");

        assertTrue(svar.contains("\r\nContent-Length: 3\r\n"), svar);
        assertTrue(svar.endsWith("\r\n\r\n"), svar);
    }

    static void undantagBlirFelsvarUtanDetaljer() throws IOException {
        String svar = send("GET /fel HTTP/1.1\r\nHost: a\r\n\r\n");

        assertTrue(svar.startsWith("HTTP/1.1 500 "), svar);
        assertTrue(!svar.contains("hemlig detalj"), svar);
    }

    static void tvetydigaVagarAvvisas() throws IOException {
        for (String path : new String[] {"/a/../hej", "/a/%2e%2e/hej", "//hej", "/a%2Fhej", "/hej%00", "/%ff"}) {
            assertEquals(400, status("GET " + path + " HTTP/1.1\r\nHost: a\r\n\r\n"), path);
        }
    }

    /** Anrop som en proxy och servern kan tolka olika (request smuggling) får aldrig nå routern. */
    static void tvetydigaAnropAvvisas() throws IOException {
        String post = "POST /eko HTTP/1.1\r\nHost: a\r\n";

        assertEquals(400, status(post + "Content-Length: 3\r\nTransfer-Encoding: chunked\r\n\r\n0\r\n\r\n"));
        assertEquals(400, status(post + "Content-Length: 3\r\nContent-Length: 4\r\n\r\nabcd"));
        assertEquals(400, status(post + "Content-Length : 3\r\n\r\nabc"));
        assertEquals(400, status("GET /hej HTTP/1.1\r\n\r\n"));
        assertEquals(400, status("GET /hej HTTP/1.1\nHost: a\n\n"));
    }

    static void kroppIBitarLases() throws IOException {
        assertTrue(send("POST /eko HTTP/1.1\r\nHost: a\r\nTransfer-Encoding: chunked\r\n\r\n"
                + "3\r\nabc\r\n2\r\nde\r\n0\r\n\r\n").endsWith("\r\n\r\nabcde"));
    }

    private static int status(String request) throws IOException {
        return Integer.parseInt(send(request).split(" ")[1]);
    }

    /** Skickar anropet som det är, i en egen anslutning, och ger hela svaret. */
    private static String send(String request) throws IOException {
        var router = Router.builder()
                .get("/hej", _ -> Response.text(200, "hej"))
                .get("/fel", _ -> {
                    throw new IllegalStateException("hemlig detalj");
                })
                .post("/eko", call -> Response.text(200,
                        new String(call.http().bytes(), StandardCharsets.UTF_8)))
                .build();
        try (var server = HttpServer.start(HttpServerOptions.DEFAULT.withPort(0), router);
                var socket = new Socket("127.0.0.1", server.port())) {
            socket.setSoTimeout(5_000);
            socket.getOutputStream().write(request.getBytes(StandardCharsets.UTF_8));
            socket.shutdownOutput();
            return new String(socket.getInputStream().readAllBytes(), StandardCharsets.UTF_8);
        }
    }
}
