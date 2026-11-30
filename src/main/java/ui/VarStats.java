package ui;

import com.google.gson.JsonObject;

/** Counts for one category (classes or interfaces) of one library. */
public class VarStats
{
	// asserted stats

	/** Num of type definitions with no type parameters */
	public int totalMonoTypes = 0;

	public int totalInVar = 0;
	public int totalCoVar = 0;
	public int totalContraVar = 0;
	public int totalBiVar = 0;

	public int totalInVarParams = 0;
	public int totalCoVarParams = 0;
	public int totalContraVarParams = 0;
	public int totalBiVarParams = 0;

	public int totalUselessWildcards = 0;
	public int totalWildCardActuals = 0;
	public int totalOverSpecified = 0;
	public int totalArgActuals = 0;

	public int totalRecVar = 0;
	public int totalRecVarParams = 0;
	public int totalParamClosureSize = 0;

	/** Number of parameterized decls */
	public int totalPDecls = 0;
	/** Num of rewritable pdecls */
	public int totalRewritablePDecls = 0;
	/** Num of rewritten decls */
	public int totalRewritten = 0;
	/** Sum of all cardinalities of flowsto sets */
	public long totalFlowsTo = 0;
	/** Sum of all cardinalities of rewritable flowsto sets */
	public long totalRewritableFlowsTo = 0;
	/** Num of decls of a variant type */
	public int totalVDecls = 0;
	/** Num of rewritable vdecls */
	public int totalRewritableVDecls = 0;
	/** Num of rewritten vdecls */
	public int totalRewrittenVDecls = 0;

	// inferred stats

	public int totalVar() { return totalCoVar + totalContraVar + totalBiVar; }
	public int totalGenerics() { return totalVar() + totalInVar; }
	public int totalTypeDefs() { return totalMonoTypes + totalGenerics(); }

	public double ratioInVar()     { return ratio(totalInVar, totalGenerics()); }
	public double ratioCoVar()     { return ratio(totalCoVar, totalGenerics()); }
	public double ratioContraVar() { return ratio(totalContraVar, totalGenerics()); }
	public double ratioBiVar()     { return ratio(totalBiVar, totalGenerics()); }
	public double ratioVar()       { return ratio(totalVar(), totalGenerics()); }

	public int totalVarParams() { return totalCoVarParams + totalContraVarParams + totalBiVarParams; }
	public int totalTypeParams() { return totalVarParams() + totalInVarParams; }

	public double ratioInVarParams()     { return ratio(totalInVarParams, totalTypeParams()); }
	public double ratioCoVarParams()     { return ratio(totalCoVarParams, totalTypeParams()); }
	public double ratioContraVarParams() { return ratio(totalContraVarParams, totalTypeParams()); }
	public double ratioBiVarParams()     { return ratio(totalBiVarParams, totalTypeParams()); }
	public double ratioVarParams()       { return ratio(totalVarParams(), totalTypeParams()); }

	public double ratioUselessWildCards() { return ratio(totalUselessWildcards, totalWildCardActuals); }
	public double ratioOverSpecified() { return ratio(totalOverSpecified, totalArgActuals); }
	public double ratioRecVar() { return ratio(totalRecVar, totalGenerics()); }

	public double ratioRecVarParams() { return ratio(totalRecVarParams, totalTypeParams()); }
	public double ratioParamClosureSize() { return ratio(totalParamClosureSize, totalTypeParams()); }

	// flowsto inferred stats

	public double ratioRewritablePDecls() { return ratio(totalRewritablePDecls, totalPDecls); }
	public double ratioRewritten() { return ratio(totalRewritten, totalPDecls); }
	public double averageFlowsToSize() { return ratio(totalFlowsTo, totalPDecls); }
	public double averageRewritableFlowsToSize() { return ratio(totalRewritableFlowsTo, totalRewritablePDecls); }
	public double ratioRewritableVDecls() { return ratio(totalRewritableVDecls, totalVDecls); }
	public double ratioRewrittenVDecls() { return ratio(totalRewrittenVDecls, totalVDecls); }

	/** Floating-point division, so 0/0 is NaN, as in the Scala version. */
	private static double ratio(double num, double denom) { return num / denom; }

	public void addFrom(VarStats other) {
		totalMonoTypes += other.totalMonoTypes;

		totalInVar     += other.totalInVar;
		totalCoVar     += other.totalCoVar;
		totalContraVar += other.totalContraVar;
		totalBiVar     += other.totalBiVar;

		totalInVarParams     += other.totalInVarParams;
		totalCoVarParams     += other.totalCoVarParams;
		totalContraVarParams += other.totalContraVarParams;
		totalBiVarParams     += other.totalBiVarParams;

		totalUselessWildcards += other.totalUselessWildcards;
		totalWildCardActuals  += other.totalWildCardActuals;
		totalArgActuals       += other.totalArgActuals;
		totalOverSpecified    += other.totalOverSpecified;

		totalRecVar           += other.totalRecVar;
		totalRecVarParams     += other.totalRecVarParams;
		totalParamClosureSize += other.totalParamClosureSize;

		totalPDecls            += other.totalPDecls;
		totalRewritablePDecls  += other.totalRewritablePDecls;
		totalRewritten         += other.totalRewritten;
		totalFlowsTo           += other.totalFlowsTo;
		totalRewritableFlowsTo += other.totalRewritableFlowsTo;
		totalVDecls            += other.totalVDecls;
		totalRewritableVDecls  += other.totalRewritableVDecls;
		totalRewrittenVDecls   += other.totalRewrittenVDecls;
	}

	public VarStats plus(VarStats other) {
		VarStats vs = new VarStats();
		vs.addFrom(this);
		vs.addFrom(other);
		return vs;
	}

	public JsonObject toJSON() {
		JsonObject o = new JsonObject();
		o.addProperty("totalMonoTypes", totalMonoTypes);

		o.addProperty("totalInVar", totalInVar);
		o.addProperty("totalCoVar", totalCoVar);
		o.addProperty("totalContraVar", totalContraVar);
		o.addProperty("totalBiVar", totalBiVar);

		o.addProperty("totalInVarParams", totalInVarParams);
		o.addProperty("totalCoVarParams", totalCoVarParams);
		o.addProperty("totalContraVarParams", totalContraVarParams);
		o.addProperty("totalBiVarParams", totalBiVarParams);

		o.addProperty("totalUselessWildcards", totalUselessWildcards);
		o.addProperty("totalWildCardActuals", totalWildCardActuals);
		o.addProperty("totalOverSpecified", totalOverSpecified);
		o.addProperty("totalArgActuals", totalArgActuals);

		o.addProperty("totalRecVar", totalRecVar);
		o.addProperty("totalRecVarParams", totalRecVarParams);
		o.addProperty("totalParamClosureSize", totalParamClosureSize);

		o.addProperty("totalPDecls", totalPDecls);
		o.addProperty("totalRewritablePDecls", totalRewritablePDecls);
		o.addProperty("totalRewritten", totalRewritten);
		o.addProperty("totalFlowsTo", totalFlowsTo);
		o.addProperty("totalRewritableFlowsTo", totalRewritableFlowsTo);
		o.addProperty("totalVDecls", totalVDecls);
		o.addProperty("totalRewritableVDecls", totalRewritableVDecls);
		o.addProperty("totalRewrittenVDecls", totalRewrittenVDecls);
		return o;
	}

	public static VarStats fromJSON(JsonObject json) {
		VarStats vs = new VarStats();
		vs.totalMonoTypes = json.get("totalMonoTypes").getAsInt();

		vs.totalInVar = json.get("totalInVar").getAsInt();
		vs.totalCoVar = json.get("totalCoVar").getAsInt();
		vs.totalContraVar = json.get("totalContraVar").getAsInt();
		vs.totalBiVar = json.get("totalBiVar").getAsInt();

		vs.totalInVarParams = json.get("totalInVarParams").getAsInt();
		vs.totalCoVarParams = json.get("totalCoVarParams").getAsInt();
		vs.totalContraVarParams = json.get("totalContraVarParams").getAsInt();
		vs.totalBiVarParams = json.get("totalBiVarParams").getAsInt();

		vs.totalUselessWildcards = json.get("totalUselessWildcards").getAsInt();
		vs.totalWildCardActuals = json.get("totalWildCardActuals").getAsInt();
		vs.totalOverSpecified = json.get("totalOverSpecified").getAsInt();
		vs.totalArgActuals = json.get("totalArgActuals").getAsInt();

		vs.totalRecVar = json.get("totalRecVar").getAsInt();
		vs.totalRecVarParams = json.get("totalRecVarParams").getAsInt();
		vs.totalParamClosureSize = json.get("totalParamClosureSize").getAsInt();

		vs.totalPDecls = json.get("totalPDecls").getAsInt();
		vs.totalRewritablePDecls = json.get("totalRewritablePDecls").getAsInt();
		vs.totalRewritten = json.get("totalRewritten").getAsInt();
		vs.totalFlowsTo = json.get("totalFlowsTo").getAsLong();
		vs.totalRewritableFlowsTo = json.get("totalRewritableFlowsTo").getAsLong();
		vs.totalVDecls = json.get("totalVDecls").getAsInt();
		vs.totalRewritableVDecls = json.get("totalRewritableVDecls").getAsInt();
		vs.totalRewrittenVDecls = json.get("totalRewrittenVDecls").getAsInt();
		return vs;
	}
}
