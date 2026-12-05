package nestedprivate;

/** A nested class's private members are accessible anywhere in the top-level
 *  class around it. VarJ skipped a private member used only through "this"
 *  in its own class body, but looked for other uses only there, so it missed
 *  calls through other instances from enclosing and sibling classes. Node's
 *  and Leaf's K became covariant, and fill's and fillLeaf's parameters
 *  "? extends String", which breaks the calls to set. See
 *  docs/known-unsafe-rewrites.md. */
public class Outer {
	static class Node<K> {
		private K key;
		private void set(K k) { key = k; }
		K get() { return key; }
	}

	// a call from the enclosing class
	void fill(Node<String> n) {
		n.set("x");
	}

	static class Middle {
		static class Leaf<K> {
			private K key;
			K get() { return key; }
		}

		// a write from a sibling of the enclosing class, two levels out
		static class Writer {
			void fillLeaf(Leaf<String> l) {
				l.key = "y";
			}
		}
	}

	// used only through "this": still skipped, so Box's K stays covariant
	static class Box<K> {
		private K item;
		private void put(K k) { this.item = k; }
		K get() { return item; }
	}

	String read(Box<String> b) {
		return b.get();
	}
}
