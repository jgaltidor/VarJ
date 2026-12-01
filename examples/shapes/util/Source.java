package util;

/** Produces values. T appears only as a return type, so VarJ infers that
 *  Source is covariant: a Source<Circle> can be used as a Source<? extends Shape>. */
public interface Source<T> {
    boolean hasNext();
    T next();
}
