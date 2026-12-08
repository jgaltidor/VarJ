package parseerrors;

import java.lang.annotation.ElementType;
import java.lang.annotation.Target;
import java.util.Iterator;

@Target(ElementType.TYPE_USE)
@interface Nullable {}

/**
 * A file that ExtendJ can't parse (unsafe rewrite 16): Java 8's type
 * annotations in type arguments are a syntax error for it. Its parser
 * recovered with invented tokens, and VarJ rewrote nested's parameter to
 * Iterator<? extends Iterator<Nullable<String>>>. No declaration in this file
 * is generalized now, not even plain.
 */
class Annotated {
	static Object nested(Iterator<Iterator<@Nullable String>> it) { return it.next().next(); }

	static Object plain(Iterator<String> it) { return it.next(); }
}
