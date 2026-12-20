package net.venomous.meteoraddon.modules.combat;

import net.minecraft.core.BlockPos;

import java.util.Locale;

// Immutable preview values shared by the client-side sample and tests.
record CrystalPreview(Site site, String target, float damage, float self, float remaining, Status status) {
    record Site(BlockPos base, int crystalId, int targetId) {
        boolean breaking() { return crystalId != 0; }
    }

    record Limits(double minimum, double maximumSelf, double reserve) {}

    enum Status {
        READY("Ready"), NO_TARGET("No target"), LOW_DAMAGE("Low damage"), NO_ITEM("Hold an End Crystal"),
        EXCESS("Self damage too high"), RESERVE("Low health after blast"), LETHAL("Lethal blast"), UNKNOWN("Unknown damage");

        final String label;
        Status(String label) { this.label = label; }

        boolean warning() {
            return this == EXCESS || this == RESERVE || this == LETHAL || this == UNKNOWN;
        }
    }

    static CrystalPreview evaluate(Site site, String name, float damage, float self, float health,
                                   boolean hasCrystal, Limits limits) {
        float remaining = health - self;
        Status status;
        if (!Float.isFinite(remaining) || !Float.isFinite(damage) || damage < 0 || self < 0) status = Status.UNKNOWN;
        else if (remaining <= 0) status = Status.LETHAL;
        else if (self > limits.maximumSelf) status = Status.EXCESS;
        else if (remaining < limits.reserve) status = Status.RESERVE;
        else if (site.targetId == 0) status = Status.NO_TARGET;
        else if (damage < limits.minimum) status = Status.LOW_DAMAGE;
        else if (!site.breaking() && !hasCrystal) status = Status.NO_ITEM;
        else status = Status.READY;
        return new CrystalPreview(site, name, damage, self, Math.max(0, remaining), status);
    }

    boolean canAct(Site confirmed) {
        return status == Status.READY && site.equals(confirmed);
    }

    boolean preferredTo(CrystalPreview other) {
        if (other == null) return true;
        if ((status == Status.READY) != (other.status == Status.READY)) return status == Status.READY;
        if (status.warning() != other.status.warning()) return !status.warning();
        return damage > other.damage || (damage == other.damage && self < other.self);
    }

    String readout() {
        if (status == Status.UNKNOWN) return "Damage unavailable";
        String hit = site.targetId == 0 ? "No target" : String.format(Locale.ROOT, "%s %.1f", target, damage);
        return String.format(Locale.ROOT, "%s   Self %.1f   Left %.1f HP", hit, self, remaining);
    }
}
