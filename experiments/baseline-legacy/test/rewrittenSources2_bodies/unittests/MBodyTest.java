package test;
import java.util.*;

class BodyTestCovar<E>
{	
	public void printFirst(List<? extends E> list) {
		E firstElem = list.get(0);
		System.out.println("list.get(0): " + firstElem);
	}
}


class BodyTestBivar<E>
{	
	public void printSize(List<?> list) {
		System.out.println("list.size(): " + list);
	}
}

class BodyTestContravar<E>
{
	private E elem = null;

	public boolean addElemTo(List<? super E> list) {
		return list.add(this.elem);
	}
}

class BodyTestInvar<E>
{
	public boolean readAndWrite(List<E> list) {
		E firstElem = list.get(0);
		return list.add(firstElem);
	}
}

class Box<E>
{
	E elem;
	
	Box(E elem) { this.elem = elem; }
	
	void setElem(E newElem) { elem = newElem; }
}


class NestedTest<E>
{
	public void printFirst(List<? extends Box<E>> boxes) {
		Box<E> firstBox = boxes.get(0);
		E firstElem = firstBox.elem;
		System.out.println("first elem in box: " + firstElem);
	}
}


public class MBodyTest
{	
	public static void main(String[] args) {
		System.out.println("tests for method body analysis");
	}
}
