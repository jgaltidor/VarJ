package ui;

import java.text.NumberFormat;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;

/**
 * LaTeX tables of the stats for the paper. Each table has a one-mode form
 * (signature-only or bodies stats) and a two-mode form that shows the
 * bodies stats highlighted under the signature-only ones. (In the Scala
 * version these were Table1 ... Table12, one class per form.)
 */
public abstract class TexTable
{
	static final String TABLE_SUFFIX = "\\end{tabular}\n";
	static final String END_ROW = " \\\\ \n";

	private final String header;

	TexTable(String header) { this.header = header; }

	/** The cells of one row, each passed through f. */
	abstract String statTexRow(VarStats vs, Function<Object, String> f);

	String statTexRow(VarStats vs) { return statTexRow(vs, String::valueOf); }

	/** One-mode table. */
	public String texTable(AllStats allstats) {
		StringBuilder sb = new StringBuilder(header);
		for (LibStats ls : allstats.allLibStats) {
			sb.append("\\multirow{3}{*}{").append(ls.name).append("} & classes & ");
			sb.append(statTexRow(ls.clsStats)).append(END_ROW);
			sb.append(" & interfaces & ");
			sb.append(statTexRow(ls.intStats)).append(END_ROW);
			sb.append(" & total & ");
			sb.append(statTexRow(ls.totalStats())).append(END_ROW);
			sb.append("\\hline \n");
		}
		LibStats total = allstats.totalLibStats();
		sb.append("\\multirow{3}{*}{").append(texBold("Total")).append("} & ")
		  .append(texBold("classes")).append(" &");
		sb.append(statTexRow(total.clsStats, TexTable::texBold)).append(END_ROW);
		sb.append(" & ").append(texBold("interfaces")).append(" & ");
		sb.append(statTexRow(total.intStats, TexTable::texBold)).append(END_ROW);
		sb.append(" & ").append(texBold("total")).append(" & ");
		sb.append(statTexRow(total.totalStats(), TexTable::texBold)).append(END_ROW);
		sb.append("\\hline \n");
		sb.append(TABLE_SUFFIX);
		return sb.toString();
	}

	/** Two-mode table: each signature-only row is followed by the bodies row. */
	public String texTable(AllStats sigStats, AllStats bodStats) {
		StringBuilder sb = new StringBuilder(header);
		int n = Math.min(sigStats.allLibStats.size(), bodStats.allLibStats.size());
		for (int i = 0; i < n; i++) {
			LibStats sig = sigStats.allLibStats.get(i);
			LibStats bod = bodStats.allLibStats.get(i);
			sb.append("\\multirow{6}{*}{").append(sig.name).append("} & classes & ");
			sb.append(statTexRow(sig.clsStats)).append(END_ROW);
			sb.append(" &    & ");
			sb.append(statTexRow(bod.clsStats, TexTable::shader)).append(END_ROW);
			sb.append(" & interfaces & ");
			sb.append(statTexRow(sig.intStats)).append(END_ROW);
			sb.append(" &    & ");
			sb.append(statTexRow(bod.intStats, TexTable::shader)).append(END_ROW);
			sb.append(" & total & ");
			sb.append(statTexRow(sig.totalStats())).append(END_ROW);
			sb.append(" &    & ");
			sb.append(statTexRow(bod.totalStats(), TexTable::shader)).append(END_ROW);
			sb.append("\\hline \n");
		}
		LibStats sig = sigStats.totalLibStats();
		LibStats bod = bodStats.totalLibStats();
		sb.append("\\multirow{6}{*}{").append(texBold("Total")).append("} & ")
		  .append(texBold("classes")).append(" &");
		sb.append(statTexRow(sig.clsStats, TexTable::texBold)).append(END_ROW);
		sb.append(" &    & ");
		sb.append(statTexRow(bod.clsStats, TexTable::shadeAndBold)).append(END_ROW);
		sb.append(" & ").append(texBold("interfaces")).append(" & ");
		sb.append(statTexRow(sig.intStats, TexTable::texBold)).append(END_ROW);
		sb.append(" &    & ");
		sb.append(statTexRow(bod.intStats, TexTable::shadeAndBold)).append(END_ROW);
		sb.append(" & ").append(texBold("total")).append(" & ");
		sb.append(statTexRow(sig.totalStats(), TexTable::texBold)).append(END_ROW);
		sb.append(" &    & ");
		sb.append(statTexRow(bod.totalStats(), TexTable::shadeAndBold)).append(END_ROW);
		sb.append("\\hline \n");
		sb.append(TABLE_SUFFIX);
		return sb.toString();
	}

	// Cell formatting. Locale.US so the output doesn't depend on the
	// machine's locale (the Scala version used the default locale).

	static String join(Object... cells) {
		StringBuilder sb = new StringBuilder();
		for (int i = 0; i < cells.length; i++) {
			if (i > 0) sb.append(" & ");
			sb.append(cells[i]);
		}
		return sb.toString();
	}

	static String decimal2String(double d) { return String.format(Locale.US, "%.2f", d); }

	static String texPercent(double d) {
		String s = NumberFormat.getPercentInstance(Locale.US).format(d);
		int slen = s.length();
		return slen < 2 ? "0\\%" : s.substring(0, slen - 1) + "\\%";
	}

	static String texBold(Object a) { return "\\textbf{" + a + "}"; }

	static String shader(Object a) { return "\\highlight{" + a + "}"; }

	static String shadeAndBold(Object a) { return "\\highlight{\\textbf{" + a + "}}"; }

	/** Table 1/2 of the Scala version: type definitions, variances, wildcards. */
	public static final TexTable TYPE_DEFS_AND_WILDCARDS = new TexTable(
		"\\begin{tabular}{|ll|c|c|c|c|c|c|c|c|c|c|c|c|c|} \\hline\n"
		+ "Library & & \\# Type     & \\# Generic  & \\multicolumn{5}{c|}{Type Definitions} & Recursive & Unnecess. & Over-specif.\\\\\n"
		+ "        & & defs & defs & invar. & variant & cov. & contrav. & biv. & variances & wildcards   & methods  \\\\\n"
		+ "\\hline\n") {
		@Override
		String statTexRow(VarStats vs, Function<Object, String> f) {
			return join(
				f.apply(vs.totalTypeDefs()),
				f.apply(vs.totalGenerics()),
				f.apply(texPercent(vs.ratioInVar())),
				f.apply(texPercent(vs.ratioVar())),
				f.apply(texPercent(vs.ratioCoVar())),
				f.apply(texPercent(vs.ratioContraVar())),
				f.apply(texPercent(vs.ratioBiVar())),
				f.apply(texPercent(vs.ratioRecVarParams())),
				f.apply(texPercent(vs.ratioUselessWildCards())),
				f.apply(texPercent(vs.ratioOverSpecified())));
		}
	};

	/** Table 3/4: parameterized declarations and rewrites. */
	public static final TexTable PARAMETERIZED_DECLS = new TexTable(
		"\n"
		+ "% Table columns: (1) Library\n"
		+ "%                (2) (category: classes, interfaces, total)\n"
		+ "%                (3) # of (parameterized) decls\n"
		+ "%                (4) # of rewritable decls\n"
		+ "%                (5) % of rewritable decls\n"
		+ "%                (6) # of rewritten decls\n"
		+ "%                (7) % of rewritten decls\n"
		+ "%                (8) Average size of flowsto set\n"
		+ "%                (9) Average size of flowsto set for rewritable decls\n"
		+ "\n"
		+ "\\begin{tabular}{|ll|c|c|c|c|c|c|c|c|} \\hline\n"
		+ "Library & & \\# Parameterized & \\# Rewritable & Rewriteable & Rewritten & Rewritten  & Flowsto   & Flowsto-R  \\\\\n"
		+ "        & &    Decl Total    & P-Decl Total  & P-Decl \\%   & Total     & Percentage & Avg. Size & Avg. Size \\\\\n"
		+ "\\hline\n") {
		@Override
		String statTexRow(VarStats vs, Function<Object, String> f) {
			return join(
				f.apply(vs.totalPDecls),
				f.apply(vs.totalRewritablePDecls),
				f.apply(texPercent(vs.ratioRewritablePDecls())),
				f.apply(vs.totalRewritten),
				f.apply(texPercent(vs.ratioRewritten())),
				f.apply(decimal2String(vs.averageFlowsToSize())),
				f.apply(decimal2String(vs.averageRewritableFlowsToSize())));
		}
	};

	/** Table 5/6: declarations of a variant type. */
	public static final TexTable VARIANT_DECLS = new TexTable(
		"\n"
		+ "% Table columns: (1) Library\n"
		+ "%                (2) (category: classes, interfaces, total)\n"
		+ "%                (3) # of variant decls,\n"
		+ "%                (4) # rewritable variant decls,\n"
		+ "%                (5) % rewritable variant decls,\n"
		+ "%                (6) # rewritten variant decls,\n"
		+ "%                (7) % rewritten variant decls\n"
		+ "\n"
		+ "\\begin{tabular}{|ll|c|c|c|c|c|} \\hline\n"
		+ "Library & & \\# Variant & Rewritable   & Rewritable & Rewritten    & Rewritten  \\\\\n"
		+ "        & & Decls      & V-Decl Total & V-Decl \\%  & V-Decl Total & V-Decl \\% \\\\\n"
		+ "\\hline\n") {
		@Override
		String statTexRow(VarStats vs, Function<Object, String> f) {
			return join(
				f.apply(vs.totalVDecls),
				f.apply(vs.totalRewritableVDecls),
				f.apply(texPercent(vs.ratioRewritableVDecls())),
				f.apply(vs.totalRewrittenVDecls),
				f.apply(texPercent(vs.ratioRewrittenVDecls())));
		}
	};

	/** Table 7/8: type parameter inference results. */
	public static final TexTable TYPE_PARAMS = new TexTable(
		"\n"
		+ "% Table columns: (1) Library\n"
		+ "%                (2) (category: classes, interfaces, total)\n"
		+ "%                (3) # of Type parameter\n"
		+ "%                (4) % of invariant type parameters\n"
		+ "%                (5) % of variant type parameters\n"
		+ "%                (6) % of covariant type parameters\n"
		+ "%                (7) % of contravariant type parameters\n"
		+ "%                (8) % of bivariant type parameters\n"
		+ "%                (9) % of recursive variance parameters\n"
		+ "\n"
		+ "\\begin{tabular}{|ll|c|c|c|c|c|c|c|c|c|c|c|c|} \\hline\n"
		+ "Library & & \\# Type   & \\multicolumn{5}{c|}{Type Parameters}     & Recursive \\\\\n"
		+ "        & & Params    & invar. & variant & cov. & contrav. & biv. & variances\\\\\n"
		+ "\\hline\n") {
		@Override
		String statTexRow(VarStats vs, Function<Object, String> f) {
			return join(
				f.apply(vs.totalTypeParams()),
				f.apply(texPercent(vs.ratioInVarParams())),
				f.apply(texPercent(vs.ratioVarParams())),
				f.apply(texPercent(vs.ratioCoVarParams())),
				f.apply(texPercent(vs.ratioContraVarParams())),
				f.apply(texPercent(vs.ratioBiVarParams())),
				f.apply(texPercent(vs.ratioRecVarParams())));
		}
	};

	/** Table 9/10: type definitions. */
	public static final TexTable TYPE_DEFS = new TexTable(
		"\\begin{tabular}{|ll|c|c|c|c|c|c|c|c|c|c|} \\hline\n"
		+ "Library & & \\#    & \\#  & \\multicolumn{5}{c|}{Type Definitions} \\\\\n"
		+ "        & & Types & Generics & invar. & variant & cov. & contrav. & biv. \\\\\n"
		+ "\\hline\n") {
		@Override
		String statTexRow(VarStats vs, Function<Object, String> f) {
			return join(
				f.apply(vs.totalTypeDefs()),
				f.apply(vs.totalGenerics()),
				f.apply(texPercent(vs.ratioInVar())),
				f.apply(texPercent(vs.ratioVar())),
				f.apply(texPercent(vs.ratioCoVar())),
				f.apply(texPercent(vs.ratioContraVar())),
				f.apply(texPercent(vs.ratioBiVar())));
		}
	};

	/** Table 11/12: unnecessary wildcards and over-specified methods. */
	public static final TexTable WILDCARDS = new TexTable(
		"\\begin{tabular}{|ll|c|c|c|c|c|c|c|c|} \\hline\n"
		+ "Library & & \\#    & \\#        & Unnecessary & Over-specified \\\\\n"
		+ "        & & Types & Generics  & wildcards   & methods  \\\\\n"
		+ "\\hline\n") {
		@Override
		String statTexRow(VarStats vs, Function<Object, String> f) {
			return join(
				f.apply(vs.totalTypeDefs()),
				f.apply(vs.totalGenerics()),
				f.apply(texPercent(vs.ratioUselessWildCards())),
				f.apply(texPercent(vs.ratioOverSpecified())));
		}
	};

	/** The tables written by TexTable's main, in order. */
	static final List<TexTable> ALL = Arrays.asList(
		TYPE_DEFS_AND_WILDCARDS, PARAMETERIZED_DECLS, VARIANT_DECLS,
		TYPE_PARAMS, TYPE_DEFS, WILDCARDS);

	/** Writes all two-mode tables from the JSON files InferStats writes. */
	public static void main(String[] args) throws java.io.IOException {
		if (args.length < 3) {
			System.err.println("usage: <out tex file> <sig json file> <bod json file>");
			System.exit(1);
		}
		AllStats sigStats = AllStats.fromJSONFile(args[1]);
		AllStats bodStats = AllStats.fromJSONFile(args[2]);
		for (int i = 0; i < ALL.size(); i++) {
			String table = ALL.get(i).texTable(sigStats, bodStats);
			if (i == 0) Utils.writeToFile(table, args[0]);
			else Utils.appendToFile(table, args[0]);
		}
	}
}
