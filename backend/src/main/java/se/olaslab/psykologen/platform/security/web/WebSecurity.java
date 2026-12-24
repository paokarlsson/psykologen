package se.olaslab.psykologen.platform.security.web;

import se.olaslab.psykologen.platform.http.Headers;
import se.olaslab.psykologen.platform.http.Response;
import se.olaslab.psykologen.platform.security.Identity;
import se.olaslab.psykologen.platform.web.AttributeKey;
import se.olaslab.psykologen.platform.web.CacheControl;
import se.olaslab.psykologen.platform.web.Filter;
import se.olaslab.psykologen.platform.web.Filter.Chain;
import se.olaslab.psykologen.platform.web.Problem;
import se.olaslab.psykologen.platform.web.Sessions;
import se.olaslab.psykologen.platform.web.WebException;
import se.olaslab.psykologen.platform.web.WebRequest;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

/** Filtret som prövar CSRF och åtkomstregler, och metoderna för att logga in och ut. */
public final class WebSecurity {
    private static final AttributeKey<SecurityContext> CONTEXT =
            AttributeKey.of("security.web.context", SecurityContext.class);
    private static final AttributeKey<WebSecurity> OWNER =
            AttributeKey.of("security.web.owner", WebSecurity.class);
    private static final AttributeKey<Identity> LOGGED_IN =
            AttributeKey.of("security.web.identity", Identity.class);
    private static final AttributeKey<Csrf.Exchange> CSRF =
            AttributeKey.of("security.web.csrf", Csrf.Exchange.class);
    private static final String MISSING_FILTER =
            "the request has no SecurityContext: register WebSecurity.filter() on the router,"
                    + " first";
    private static final int MAXIMUM_SESSIONS = 10;
    private final List<Rule> rules;
    private final Sessions sessions;
    private final Csrf.Protection csrf;
    private final Response unauthorized;
    private final Response forbidden;
    private final Filter filter;

    private WebSecurity(List<Rule> rules, Sessions sessions, Csrf.Protection csrf) {
        this.rules = rules;
        this.sessions = sessions;
        this.csrf = csrf;
        unauthorized = Problem.of(401).toResponse().withHeader("Cache-Control", "no-store");
        forbidden = Problem.of(403).toResponse().withHeader("Cache-Control", "no-store");
        filter = this::apply;
    }

    public static Builder builder() {
        return new Builder();
    }

    public Filter filter() {
        return filter;
    }

    public static Identity requireIdentity(WebRequest request) {
        var identity = context(request).identity();
        if (identity.isPresent()) {
            return identity.get();
        }

        WebSecurity security =
                request.attribute(OWNER)
                        .orElseThrow(() -> new IllegalStateException(MISSING_FILTER));
        throw new Unauthorized(security);
    }

    public static void login(WebRequest request, Identity identity) {
        Objects.requireNonNull(request, "request");
        Objects.requireNonNull(identity, "identity");
        WebSecurity security = requireSessions(request, "login");
        Sessions.renewFor(request, identity.name(), MAXIMUM_SESSIONS).put(LOGGED_IN, identity);
        security.renewToken(request, "login");
    }

    public static void logout(WebRequest request) {
        Objects.requireNonNull(request, "request");
        WebSecurity security = requireSessions(request, "logout");
        Sessions.invalidate(request);
        security.renewToken(request, "logout");
    }

    private static WebSecurity requireSessions(WebRequest request, String what) {
        WebSecurity security =
                request.attribute(OWNER)
                        .orElseThrow(
                                () ->
                                        new IllegalStateException(
                                                "WebSecurity."
                                                        + what
                                                        + " needs a request that passed the"
                                                        + " security filter: register"
                                                        + " WebSecurity.filter() on the router,"
                                                        + " first, for a WebSecurity built with"
                                                        + " sessions(...)"));
        if (security.sessions != null) {
            return security;
        }

        throw new IllegalStateException(
                "WebSecurity."
                        + what
                        + " needs sessions: build the WebSecurity with"
                        + " WebSecurity.builder().sessions(sessions) and register only"
                        + " security.filter()");
    }

    private void renewToken(WebRequest request, String what) {
        if (csrf != null) {
            request.attribute(CSRF)
                    .orElseThrow(
                            () ->
                                    new IllegalStateException(
                                            "the request has no CSRF state: pass WebSecurity."
                                                    + what
                                                    + " the request the handler got"))
                    .renew(what);
        }
    }

    private static SecurityContext context(WebRequest request) {
        Objects.requireNonNull(request, "request");
        return request.attribute(CONTEXT)
                .orElseThrow(() -> new IllegalStateException(MISSING_FILTER));
    }

    private Response apply(WebRequest request, Chain chain) throws Exception {
        if (request.attribute(CONTEXT).isPresent()) {
            throw new IllegalStateException(
                    "the security filter ran twice for one request: register WebSecurity.filter()"
                            + " once, on the router");
        }

        if (sessions == null) {
            return secure(request, chain);
        }

        boolean[] entered = new boolean[1];

        try {
            return sessions.filter()
                    .filter(
                            request,
                            webRequest -> {
                                entered[0] = true;
                                return secure(webRequest, chain);
                            });
        } catch (IllegalStateException e) {
            if (entered[0]) {
                throw e;
            }

            throw new IllegalStateException(
                    "the session filter already ran for the request: with"
                        + " WebSecurity.builder().sessions(...) the security filter runs it itself,"
                        + " so register only security.filter(), not sessions.filter()",
                    e);
        }
    }

    private Response secure(WebRequest request, Chain chain) throws Exception {
        if (csrf == null) {
            return authorize(request, chain);
        }

        Csrf.Exchange begin = csrf.begin(request);

        Response response;
        try {
            response =
                    begin.allowed()
                            ? authorize(request.withAttribute(CSRF, begin), chain)
                            : forbidden;
        } catch (Throwable e) {
            begin.abandon();
            throw e;
        }

        return begin.finish(response);
    }

    private Response authorize(WebRequest request, Chain chain) throws Exception {
        var identity = sessionIdentity(request);

        WebRequest attribute =
                request.withAttribute(CONTEXT, new SecurityContext(identity))
                        .withAttribute(OWNER, this);

        for (Rule rule : rules) {
            if (rule.matcher().matches(attribute)) {
                if (!rule.access().allows(identity)) {
                    return denied(identity);
                }

                Response response = chain.proceed(attribute);
                return identity.isPresent() ? CacheControl.forIdentity(response) : response;
            }
        }

        return denied(identity);
    }

    private Optional<Identity> sessionIdentity(WebRequest request) {
        return sessions == null
                ? Optional.empty()
                : Sessions.find(request).flatMap(session -> session.get(LOGGED_IN));
    }

    private Response denied(Optional<Identity> identity) {
        return identity.isPresent() ? forbidden : unauthorized;
    }

    @Override
    public String toString() {
        return "WebSecurity["
                + rules.size()
                + " rules"
                + (sessions == null ? "" : ", sessions")
                + (csrf == null ? "" : ", csrf")
                + "]";
    }

    public static final class Builder {
        private final List<Rule> rules = new ArrayList<>();
        private final List<Sessions> sessions = new ArrayList<>();
        private final List<Csrf> csrf = new ArrayList<>();

        private Builder() {}

        public Builder sessions(Sessions sessions) {
            this.sessions.add(Objects.requireNonNull(sessions, "sessions"));
            return this;
        }

        public Builder csrf(Csrf csrf) {
            this.csrf.add(Objects.requireNonNull(csrf, "csrf"));
            return this;
        }

        public Builder rule(RequestMatcher matcher, AccessRule access) {
            rules.add(
                    new Rule(
                            Objects.requireNonNull(matcher, "matcher"),
                            Objects.requireNonNull(access, "access")));
            return this;
        }

        public WebSecurity build() {
            List<String> values = new ArrayList<>();
            int lastRule = -1;

            for (int i = 0; i < rules.size(); i++) {
                if (lastRule >= 0) {
                    values.add(
                            "rule "
                                    + (i + 1)
                                    + " comes after anyRequest() in rule "
                                    + (lastRule + 1)
                                    + " and can never match");
                } else if (rules.get(i).matcher() == RequestMatcher.anyRequest()) {
                    lastRule = i;
                }
            }

            if (sessions.size() > 1) {
                values.add(
                        "sessions(...) is called "
                                + sessions.size()
                                + " times; call it once, with the one Sessions of the router");
            }

            if (this.csrf.size() > 1) {
                values.add("csrf(...) is called " + this.csrf.size() + " times; call it once");
            }

            Csrf.Protection csrf =
                    this.csrf.size() == 1 ? this.csrf.getFirst().protection(values) : null;
            if (!values.isEmpty()) {
                throw new IllegalArgumentException(String.join("\n", values));
            }

            return new WebSecurity(
                    List.copyOf(rules), sessions.isEmpty() ? null : sessions.getFirst(), csrf);
        }
    }

    private record Rule(RequestMatcher matcher, AccessRule access) {}

    private static final class Unauthorized extends WebException {
        private static final long serialVersionUID = 1L;
        private final transient WebSecurity owner;

        Unauthorized(WebSecurity owner) {
            super(401, null, null, Headers.EMPTY);
            this.owner = owner;
        }

        @Override
        public Response toResponse(WebRequest webRequest) {
            return owner.unauthorized;
        }
    }
}
