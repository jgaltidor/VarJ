package ui;

import java.io.FileOutputStream;
import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;

public final class Utils
{
	private Utils() {}

	/** Writes str and a line separator to the file, replacing its contents. */
	public static void writeToFile(String str, String filepath) throws IOException {
		write(str, filepath, false);
	}

	/** Appends str and a line separator to the file. */
	public static void appendToFile(String str, String filepath) throws IOException {
		write(str, filepath, true);
	}

	private static void write(String str, String filepath, boolean append) throws IOException {
		try (PrintWriter writer = new PrintWriter(new OutputStreamWriter(
				new FileOutputStream(filepath, append), StandardCharsets.UTF_8))) {
			writer.println(str);
		}
	}

	public static String readFile(String filepath) throws IOException {
		return new String(Files.readAllBytes(Paths.get(filepath)), StandardCharsets.UTF_8);
	}
}
