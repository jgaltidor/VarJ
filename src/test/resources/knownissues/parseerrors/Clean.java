package parseerrors;

import java.util.Iterator;

/** A file that parses: its declarations are generalized, unless they reach the file that doesn't. */
class Clean {
	// Rewritten: Iterator<? extends String>.
	static Object alone(Iterator<String> it) { return it.next(); }

	// Flows to Annotated.plain, which keeps its type, so it keeps its own.
	static Object passes(Iterator<String> it) { return Annotated.plain(it); }
}
