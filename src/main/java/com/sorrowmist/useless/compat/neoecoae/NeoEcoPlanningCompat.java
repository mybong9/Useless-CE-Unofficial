package com.sorrowmist.useless.compat.neoecoae;

import appeng.api.networking.crafting.ICraftingPlan;
import cn.dancingsnow.neoecoae.api.me.diagnostics.ECOCraftingPlanDiagnostics;
import cn.dancingsnow.neoecoae.api.me.planning.ECOPlanningResultRegistry;
import cn.dancingsnow.neoecoae.grid.crafting.planner.ae2.ECOExactCraftingPlan;
import net.minecraftforge.fml.ModList;

/** Keeps ECO's confirmed execution vector intact without linking ECO on the ordinary AE2 path. */
public final class NeoEcoPlanningCompat {
    private NeoEcoPlanningCompat() {
    }

    public static boolean shouldPreserveSubmissionPlan(ICraftingPlan plan) {
        return ModList.get().isLoaded("neoecoae") && PlanningApi.shouldPreserveSubmissionPlan(plan);
    }

    private static final class PlanningApi {
        static boolean shouldPreserveSubmissionPlan(ICraftingPlan plan) {
            // submitJob runs before the CPU starts. ECO's confirmation alias exists here only.
            if (plan instanceof ECOExactCraftingPlan
                    || ECOPlanningResultRegistry.shouldPreserveSubmissionPlan(plan)) return true;
            // Direct AE2 requesters can submit without a confirmation screen. Only protect a
            // proven cyclic task vector, never another planner's candidate for the same output.
            if (plan instanceof ECOCraftingPlanDiagnostics diagnostics
                    && ECOPlanningResultRegistry.cycleSafetyRequired(plan, diagnostics.neoecoae$getPlanningResult())) {
                return true;
            }
            return ECOPlanningResultRegistry.cycleSafetyRequired(plan, ECOPlanningResultRegistry.findExact(plan));
        }
    }
}
