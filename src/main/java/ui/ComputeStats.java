package ui;

import org.extendj.ast.ASTNode;
import org.extendj.ast.DVar;
import org.extendj.ast.TypeDecl;
import org.extendj.ast.Value;

import java.util.List;

public final class ComputeStats
{
	private ComputeStats() {}

	public static LibStats computeStats(List<TypeDecl> typeDecls) {
		LibStats libstats = new LibStats();
		long startTime = System.currentTimeMillis();
		for (TypeDecl typ : typeDecls) {
			if (!typ.isClassDecl() && !typ.isInterfaceDecl()) continue;
			VarStats vstats = typ.isClassDecl() ? libstats.clsStats : libstats.intStats;
			vstats.totalUselessWildcards += typ.uselessWildCardsInSig();
			vstats.totalWildCardActuals  += typ.numWildCardActualsInSig();
			vstats.totalOverSpecified    += typ.overSpecifiedActualsInSig();
			vstats.totalArgActuals       += typ.numMethArgTypeActualsInSig();

			vstats.totalPDecls            += typ.numPDeclsInSig();
			vstats.totalRewritablePDecls  += typ.numRewritablePDeclsInSig();
			vstats.totalRewritten         += typ.numRewrittenInSig();
			vstats.totalFlowsTo           += typ.numFlowsToInSig();
			vstats.totalRewritableFlowsTo += typ.numRewritableFlowsToInSig();
			vstats.totalVDecls            += typ.numVDeclsInSig();
			vstats.totalRewritableVDecls  += typ.numRewritableVDeclsInSig();
			vstats.totalRewrittenVDecls   += typ.numRewrittenVDeclsInSig();

			if (!typ.isGenericType()) {
				vstats.totalMonoTypes += 1;
				continue;
			}
			boolean isInvariant = false, isCovariant = false, isContravariant = false,
				isBivariant = false, isRecVar = false;
			for (DVar dvar : typ.typeParamDVars()) {
				Value variance = dvar.eval();
				if (variance.equals(ASTNode.INVARIANT)) {
					vstats.totalInVarParams += 1;
					isInvariant = true;
				} else if (variance.equals(ASTNode.COVARIANT)) {
					vstats.totalCoVarParams += 1;
					isCovariant = true;
				} else if (variance.equals(ASTNode.CONTRAVARIANT)) {
					vstats.totalContraVarParams += 1;
					isContravariant = true;
				} else if (variance.equals(ASTNode.BIVARIANT)) {
					vstats.totalBiVarParams += 1;
					isBivariant = true;
				}
				if (dvar.isRecursivelyBounded()) {
					isRecVar = true;
					vstats.totalRecVarParams += 1;
				}
			}
			if (isInvariant)     vstats.totalInVar += 1;
			if (isCovariant)     vstats.totalCoVar += 1;
			if (isContravariant) vstats.totalContraVar += 1;
			if (isBivariant)     vstats.totalBiVar += 1;
			if (isRecVar)        vstats.totalRecVar += 1;
		}
		// # of milliseconds to analyze library
		libstats.runningTime = System.currentTimeMillis() - startTime;
		return libstats;
	}
}
