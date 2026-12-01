package util;

/** Consumes values. T appears only as a parameter type, so VarJ infers that
 *  Sink is contravariant: a Sink<Shape> can be used as a Sink<? super Square>. */
public interface Sink<T> {
    void put(T value);
}
