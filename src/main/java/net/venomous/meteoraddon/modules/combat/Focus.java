package net.venomous.meteoraddon.modules.combat;

record Focus(boolean reachable, boolean locked, double dot, double distanceSq, double health) {
    enum Reach { Prefer, Only, Ignore }
    enum Priority { Crosshair, Nearest, LowestHealth }

    boolean beats(Focus best, Reach reach, Priority priority) {
        if (reach == Reach.Only && !reachable) return false;
        if (best == null) return true;
        if (reach == Reach.Prefer && reachable != best.reachable) return reachable;
        if (locked != best.locked) return locked;
        return switch (priority) {
            case Crosshair -> dot > best.dot;
            case Nearest -> distanceSq < best.distanceSq;
            case LowestHealth -> health < best.health;
        };
    }
}
