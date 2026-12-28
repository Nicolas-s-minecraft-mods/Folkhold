package io.github.nicolasgoyon.folkhold.core.sim.village.freeplan;

import java.util.Optional;

/**
 * The ground plan of a new village with the grid of its site.
 *
 * <p>On a site that lets a village have 2 banks ({@link SiteGrid#withTwoBanks}), the plan first looks for a bridge (see
 * {@link RiverCrossing}). In the grid, the deck of the bridge is ground. Thus the region, the walls, the gates and the
 * streets go over the river with no other rule. The village stays on one bank when its outer wall holds too little
 * ground on the other bank, or when no land gate is there.
 *
 * @param site   the grid, with the deck of the bridge
 * @param region the ground with a walk from the plaza
 * @param plan   the plaza, the walls, the gates and the bridge
 */
record Ground(SiteGrid site, Region region, GroundPlan plan) {
    /** Plans the ground of a village. */
    static Ground of(SiteGrid site, GroundPlan.Size size) {
        Plaza plaza = Plaza.find(site);
        Region region = new Region(site, plaza);
        Optional<Bridge> bridge = site.twoBanks() ? RiverCrossing.find(site, plaza, region) : Optional.empty();
        return bridge.map(found -> of(site.withDeck(found), plaza, size)).filter(Ground::hasGateOnFarBank)
                .orElseGet(() -> of(site, plaza, region, size));
    }

    private static Ground of(SiteGrid site, Plaza plaza, GroundPlan.Size size) {
        return of(site, plaza, new Region(site, plaza), size);
    }

    private static Ground of(SiteGrid site, Plaza plaza, Region region, GroundPlan.Size size) {
        return new Ground(site, region, GroundPlan.of(site, plaza, region, size));
    }

    private boolean hasGateOnFarBank() {
        boolean[] far = plan.outerWall().farBank(site);
        return plan.gates().stream().anyMatch(gate -> gate.kind() == Gate.Kind.LAND && far[gate.cell()]);
    }
}
