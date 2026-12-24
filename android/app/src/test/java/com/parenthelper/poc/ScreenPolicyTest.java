package com.parenthelper.poc;

import static com.parenthelper.poc.ScreenPolicy.Guard.*;
import static org.junit.Assert.*;
import org.junit.Test;

public class ScreenPolicyTest {
    private static final String OWN="com.parent.helper.app";
    private static void check(ScreenPolicy.Guard expected,String... packages){
        for(String p:packages)assertEquals(p,expected,ScreenPolicy.forPackage(p,OWN));
    }
    @Test public void everydayAppsAreOpen(){
        check(OPEN,"com.whatsapp","com.google.android.youtube","com.google.android.apps.photos","com.coloros.gallery3d",
            "com.vivo.gallery","com.sec.android.gallery3d","com.android.settings","com.android.systemui","com.android.camera","com.cupid.app");
    }
    @Test public void onlyTheOwnerAnswersPromptsOrTouchesParentHelper(){
        check(LOOK,OWN,null,"com.android.permissioncontroller","com.google.android.permissioncontroller",
            "com.google.android.packageinstaller","com.vivo.permissionmanager","com.coloros.securitypermission","com.android.vpndialogs");
    }
    @Test public void moneyAppsAreHidden(){
        check(HIDDEN,"com.phonepe.app","com.google.android.apps.nbu.paisa.user","net.one97.paytm","in.org.npci.upiapp",
            "com.sbi.lotusintouch","com.sbi.SBIFreedomPlus","com.csam.icici.bank.imobile","com.canarabank.mobility","com.samsung.android.spay");
    }
    @Test public void strictestWins(){
        assertEquals(HIDDEN,OPEN.strictest(HIDDEN));assertEquals(LOOK,LOOK.strictest(OPEN));
        for(ScreenPolicy.Guard g:ScreenPolicy.Guard.values())assertEquals(g,ScreenPolicy.Guard.parse(g.wire));
        assertNull(ScreenPolicy.Guard.parse("other"));
    }
}
