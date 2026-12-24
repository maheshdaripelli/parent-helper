package com.parenthelper.poc;

import java.util.Arrays;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Which screens the helper may touch, only look at, or not see at all.
 * Best effort: a banking app not matched here is still protected by its own secure-window flag, if it sets one. */
final class ScreenPolicy {
    /** Ordered from least to most restrictive. */
    enum Guard {
        OPEN("open"), LOOK("look"), HIDDEN("hidden");
        final String wire;
        Guard(String wire){this.wire=wire;}
        Guard strictest(Guard other){return ordinal()>=other.ordinal()?this:other;}
        static Guard parse(String value){for(Guard g:values())if(g.wire.equals(value))return g;return null;}
    }
    private static final Set<String> MONEY=new HashSet<>(Arrays.asList(
        "com.phonepe.app","com.google.android.apps.nbu.paisa.user","net.one97.paytm","in.org.npci.upiapp",
        "com.sbi.lotusintouch","com.sbi.sbifreedomplus","com.snapwork.hdfc","com.csam.icici.bank.imobile",
        "com.axis.mobile","com.msf.kbank.mobile","com.dreamplug.androidapp","com.samsung.android.spay",
        "com.google.android.apps.walletnfcrel","com.google.android.apps.authenticator2"));
    private static final Pattern MONEY_WORD=Pattern.compile("bank|paytm|phonepe|wallet|(^|\\.)upi|bhim");
    private ScreenPolicy(){}

    /** Own app: the helper must never press this phone's approve or renew buttons.
     * Permission and install prompts: only the phone's owner may answer those. */
    static Guard forPackage(String pkg,String ownPackage){
        if(pkg==null)return Guard.LOOK;
        String p=pkg.toLowerCase(Locale.ROOT);
        if(MONEY.contains(p)||MONEY_WORD.matcher(p).find())return Guard.HIDDEN;
        if(pkg.equals(ownPackage)||p.contains("permission")||p.contains("packageinstaller")
            ||p.equals("com.android.vpndialogs")||p.equals("com.lbe.security.miui"))return Guard.LOOK;
        return Guard.OPEN;
    }
}
