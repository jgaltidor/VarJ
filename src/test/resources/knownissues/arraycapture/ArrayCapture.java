package arraycapture;

/** Reduced from jpaul's ConstraintSystem (method-body analysis): the method
 *  bodies only read values, so V could get "? extends E[]". But indexing the
 *  value directly then fails, whatever the element type ("array required,
 *  but CAP#1 found"): a captured type variable with an array bound isn't an
 *  array type. So VarJ keeps the type argument fixed when the value is
 *  indexed directly, and still generalizes it when the value goes through a
 *  local variable or only .length is read.
 *  See docs/known-unsafe-rewrites.md. */
interface Table<K, V> {
	V get(K key);
	void put(K key, V value);
}

class Box<V> {
	V value;
	void set(V v) { value = v; }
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

	static Integer field(Box<Integer[]> box) {
		return box.value[0];
	}

	static int fieldThenCall(Box<Integer[]> box) {
		return box.value[0].intValue();
	}

	static Integer viaLocal(Table<String, Integer[]> table) {
		Integer[] values = table.get("a");
		return values[0];
	}

	static int length(Table<String, Integer[]> table) {
		return table.get("a").length;
	}
}
