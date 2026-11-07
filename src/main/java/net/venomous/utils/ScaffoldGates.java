package net.venomous.utils;

import java.util.Collection;

// block choice and head-pitch gate for v-scaffold, no minecraft types.
// whitelist/blacklist/pitch-check mirror Vape's Scaffold settings. the pitch gate complements
// pitch-assist (which pitches you down near edges to defeat NCP/Vulcan checks) by refusing to
// place unless the head is already pointed where a bridging player would point it
public final class ScaffoldGates {
    private ScaffoldGates() {
    }

    // a blacklist entry always wins; a whitelist only restricts once it has entries, so turning
    // the feature on without picking anything doesn't silently stop the module
    public static boolean blockAllowed(boolean inWhitelist, boolean inBlacklist,
                                       Collection<?> whitelist, Collection<?> blacklist) {
        if (inBlacklist) return false;
        if (whitelist == null || whitelist.isEmpty()) return true;
        return inWhitelist;
    }

    // block may be null: only allowed when neither list restricts
    public static boolean blockAllowed(Object block, Collection<?> whitelist, Collection<?> blacklist) {
        if (block == null) {
            return (whitelist == null || whitelist.isEmpty()) && (blacklist == null || blacklist.isEmpty());
        }

        return blockAllowed(contains(whitelist, block), contains(blacklist, block), whitelist, blacklist);
    }

    private static boolean contains(Collection<?> set, Object block) {
        return set != null && set.contains(block);
    }

    // minecraft pitch: -90 straight up, +90 straight down, so looking down by at least threshold
    // is pitch >= threshold. 0 disables the gate (the default)
    public static boolean pitchAllows(float playerPitch, int thresholdDeg) {
        if (thresholdDeg <= 0) return true;
        return playerPitch >= thresholdDeg;
    }
}
