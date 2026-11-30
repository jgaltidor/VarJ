package test;

interface C<X>
{
	X foo(C<?> csx);
	void bar(D<?> dsx);
}

interface D<Y>
{
	void baz(C<? extends Y> cs);
}

public class PLDITest
{
	public static void main(String[] args) {
		System.out.println("Executed test.PLDITest successfully");
	}
}
