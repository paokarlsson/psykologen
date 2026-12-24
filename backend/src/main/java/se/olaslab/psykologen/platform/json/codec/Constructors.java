package se.olaslab.psykologen.platform.json.codec;

/** Konstruktorer med olika många argument, för {@link JsonCodec}. */
public final class Constructors {
    private Constructors() {}

    @FunctionalInterface
    public interface Of1<A, R> {
        R create(A a);
    }

    @FunctionalInterface
    public interface Of13<A, B, C, D, E, F, G, H, I, J, K, L, M, R> {
        R create(A a, B b, C c, D d, E e, F f, G g, H h, I i, J j, K k, L l, M m);
    }

    @FunctionalInterface
    public interface Of2<A, B, R> {
        R create(A a, B b);
    }

    @FunctionalInterface
    public interface Of3<A, B, C, R> {
        R create(A a, B b, C c);
    }

    @FunctionalInterface
    public interface Of4<A, B, C, D, R> {
        R create(A a, B b, C c, D d);
    }

    @FunctionalInterface
    public interface Of7<A, B, C, D, E, F, G, R> {
        R create(A a, B b, C c, D d, E e, F f, G g);
    }

    @FunctionalInterface
    public interface Of8<A, B, C, D, E, F, G, H, R> {
        R create(A a, B b, C c, D d, E e, F f, G g, H h);
    }
}
