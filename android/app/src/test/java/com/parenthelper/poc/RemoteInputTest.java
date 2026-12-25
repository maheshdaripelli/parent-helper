package com.parenthelper.poc;

import static org.junit.Assert.*;
import org.junit.Test;

public class RemoteInputTest {
    private static void roundTrip(String expected,RemoteInput input){
        assertEquals(expected,input.wire());
        RemoteInput back=RemoteInput.parse(expected);
        assertNotNull(expected,back);assertEquals(expected,back.wire());assertEquals(input.kind,back.kind);
    }
    @Test public void everyCommandSurvivesTheTrip(){
        roundTrip("input:tap:432:960:0:959",RemoteInput.touch(RemoteInput.Kind.TAP,432,960,0,959));
        roundTrip("input:hold:960:432:959:0",RemoteInput.touch(RemoteInput.Kind.HOLD,960,432,959,0));
        roundTrip("input:swipe:432:960:200:800:200:100:300",RemoteInput.swipe(432,960,200,800,200,100,300));
        roundTrip("input:back",RemoteInput.key(RemoteInput.Kind.BACK));
        roundTrip("input:home",RemoteInput.key(RemoteInput.Kind.HOME));
        roundTrip("input:recents",RemoteInput.key(RemoteInput.Kind.RECENTS));
        roundTrip("input:notifications",RemoteInput.key(RemoteInput.Kind.NOTIFICATIONS));
        roundTrip("input:enter",RemoteInput.key(RemoteInput.Kind.ENTER));
        roundTrip("input:delete",RemoteInput.key(RemoteInput.Kind.DELETE));
        for(RemoteInput.App a:RemoteInput.App.values()){
            roundTrip("input:open:"+a.wire(),RemoteInput.open(a));
            assertEquals(a,RemoteInput.parse("input:open:"+a.wire()).app());
        }
        roundTrip("input:type:Meet at 10:30",RemoteInput.type("Meet at 10:30"));
        roundTrip("input:type:నమస్కారం 🙏",RemoteInput.type("నమస్కారం 🙏"));
    }
    @Test public void rejectsAnythingElse(){
        for(String bad:new String[]{null,"","tap:1:1:0:0","input:","input:open:com.whatsapp","input:open:","input:open:phonepe","input:open:WHATSAPP","input:tap:432:960:432:0",
            "input:tap:432:960:0:960","input:tap:432:960:-1:0","input:tap:432:960:1","input:tap:0:0:0:0","input:tap:9999:960:1:1",
            "input:back:1","input:type:","input:type:a\nb","input:swipe:432:960:1:1:1:1","input:tap:٤:2:1:1","input:TAP:432:960:1:1"})
            assertNull(String.valueOf(bad),RemoteInput.parse(bad));
    }
    @Test public void swipeTimeIsBounded(){
        assertEquals(RemoteInput.MAX_SWIPE,RemoteInput.swipe(10,10,0,0,9,9,60000).millis);
        assertEquals(RemoteInput.MIN_SWIPE,RemoteInput.swipe(10,10,0,0,9,9,1).millis);
    }
    @Test public void longTextIsCutWithoutBreakingALetter(){
        StringBuilder many=new StringBuilder();for(int i=0;i<600;i++)many.append("🙏");
        String sent=RemoteInput.type(many.toString()).text;
        assertEquals(RemoteInput.MAX_TEXT,sent.codePointCount(0,sent.length()));
        assertNull(RemoteInput.type(""));
        assertEquals("a b",RemoteInput.type("a\nb").text);
    }
}
