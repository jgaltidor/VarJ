package arraycapture;

/** Reduced from jpaul's ConstraintSystem (method-body analysis): the method
 *  bodies only read values, so V gets "? extends E[]". Indexing the result
 *  directly then fails, whatever the element type ("array required, but
 *  CAP#1 found"): a captured type variable with an array bound isn't an array
 *  type. Going through a local variable or reading .length still compiles.
 *  See docs/known-unsafe-rewrites.md. */
interface Table<K, V> {
	V get(K key);
	void put(K key, V value);
}

class ArrayCapture {
	static int primitive(Table<String, int[]> table) {
		return table.get("a")[0];
	}

	static Integer finalElement(Table<String, Integer[]> table) {
		return table.get("a")[0];
	}

	static Number nonFinalElement(Table<String, Number[]> table) {
		return table.get("a")[0];
	}

	static Integer viaLocal(Table<String, Integer[]> table) {
		Integer[] values = table.get("a");
		return values[0];
	}

	static int length(Table<String, Integer[]> table) {
		return table.get("a").length;
	}
}
