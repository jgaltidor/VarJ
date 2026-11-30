package test;
import java.util.*;

public class IncludesExcludesTest
{
	public static Iterator<? extends String> foo1(List<? extends String> list) {
		Iterator<? extends String> itr = list.iterator();
		String firstString = itr.next();
		System.out.println("firstString: " + firstString);
		return itr;
	}

	public static Iterator<? extends String> foo2(List<? extends String> list) {
		Iterator<? extends String> itr = list.iterator();
		String firstString = itr.next();
		System.out.println("firstString: " + firstString);
		return itr;
	}

	public static Iterator<? extends String> foo3(List<? extends String> list) {
		Iterator<? extends String> itr = list.iterator();
		String firstString = itr.next();
		System.out.println("firstString: " + firstString);
		return itr;
	}

	public static Iterator<? extends String> foo4(List<? extends String> list) {
		Iterator<? extends String> itr = list.iterator();
		String firstString = itr.next();
		System.out.println("firstString: " + firstString);
		return itr;
	}
}
