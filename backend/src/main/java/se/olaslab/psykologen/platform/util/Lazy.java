package se.olaslab.psykologen.platform.util;

import java.util.Objects;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.Supplier;

/** Ett värde som räknas ut en gång, första gången det behövs. */
public final class Lazy<T> implements Supplier<T> {
    private final ReentrantLock lock = new ReentrantLock();
    private Supplier<? extends T> supplier;
    private volatile T value;

    private Lazy(Supplier<? extends T> supplier) {
        this.supplier = supplier;
    }

    public static <T> Lazy<T> of(Supplier<? extends T> supplier) {
        return new Lazy<>(Objects.requireNonNull(supplier, "supplier"));
    }

    @Override
    public T get() {
        var value = this.value;
        if (value != null) {
            return value;
        }

        if (lock.isHeldByCurrentThread()) {
            throw new IllegalStateException("Lazy.get() was called from within its own supplier");
        }

        lock.lock();

        Object result;
        try {
            value = this.value;
            if (value == null) {
                value = supplier.get();
                if (value == null) {
                    throw new NullPointerException(
                            "the supplier of a Lazy returned null; a Lazy cannot hold null (use"
                                    + " Optional for a value that may be absent)");
                }

                this.value = value;
                supplier = null;
            }

            result = value;
        } finally {
            lock.unlock();
        }

        return (T) result;
    }

    public boolean isComputed() {
        return value != null;
    }

    @Override
    public String toString() {
        return isComputed() ? "Lazy[computed]" : "Lazy[not computed]";
    }
}
