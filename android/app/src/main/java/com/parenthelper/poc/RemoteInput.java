package com.parenthelper.poc;

import java.util.regex.Pattern;

/** One helper touch or key. Positions are pixels in the screen picture the helper saw.
 * Only the few everyday apps in App can be opened. There is no command to approve prompts or read data. */
final class RemoteInput {
    enum Kind { TAP, HOLD, SWIPE, BACK, HOME, RECENTS, NOTIFICATIONS, ENTER, DELETE, TYPE, OPEN }
    enum App {
        WHATSAPP("WhatsApp"), YOUTUBE("YouTube"), GALLERY("Gallery"), CAMERA("Camera"), SETTINGS("Settings");
        final String label;
        App(String label){this.label=label;}
        String wire(){return name().toLowerCase(java.util.Locale.ROOT);}
    }
    static final int MAX_TEXT=500, MIN_SWIPE=80, MAX_SWIPE=2000;
    private static final String PREFIX="input:";
    private static final Pattern NUMBER=Pattern.compile("[0-9]{1,4}");
    final Kind kind;
    final int width,height,x1,y1,x2,y2,millis;
    final String text;

    private RemoteInput(Kind kind,int width,int height,int x1,int y1,int x2,int y2,int millis,String text){
        this.kind=kind;this.width=width;this.height=height;
        this.x1=x1;this.y1=y1;this.x2=x2;this.y2=y2;this.millis=millis;this.text=text;
    }
    boolean isTouch(){return kind==Kind.TAP||kind==Kind.HOLD||kind==Kind.SWIPE;}

    static RemoteInput key(Kind kind){
        if(kind==Kind.TAP||kind==Kind.HOLD||kind==Kind.SWIPE||kind==Kind.TYPE||kind==Kind.OPEN)throw new IllegalArgumentException();
        return new RemoteInput(kind,0,0,0,0,0,0,0,"");
    }
    static RemoteInput touch(Kind kind,int width,int height,int x,int y){
        if(kind!=Kind.TAP&&kind!=Kind.HOLD)throw new IllegalArgumentException();
        return checked(new RemoteInput(kind,width,height,x,y,x,y,0,""));
    }
    static RemoteInput swipe(int width,int height,int x1,int y1,int x2,int y2,long millis){
        return checked(new RemoteInput(Kind.SWIPE,width,height,x1,y1,x2,y2,
            (int)Math.max(MIN_SWIPE,Math.min(MAX_SWIPE,millis)),""));
    }
    static RemoteInput open(App app){return new RemoteInput(Kind.OPEN,0,0,0,0,0,0,0,app.wire());}
    App app(){for(App a:App.values())if(a.wire().equals(text))return a;return null;}
    /** Null when there is nothing sendable. Line breaks become spaces. */
    static RemoteInput type(String value){
        String clean=value.replaceAll("[\\x00-\\x1f\\x7f]"," ");
        int count=clean.codePointCount(0,clean.length());
        if(count>MAX_TEXT)clean=clean.substring(0,clean.offsetByCodePoints(0,MAX_TEXT));
        return clean.isEmpty()?null:new RemoteInput(Kind.TYPE,0,0,0,0,0,0,0,clean);
    }
    private static boolean inside(int v,int size){return v>=0&&v<size;}
    private static RemoteInput checked(RemoteInput i){
        if(i.width<1||i.height<1||i.width>4096||i.height>4096||!inside(i.x1,i.width)||!inside(i.x2,i.width)
            ||!inside(i.y1,i.height)||!inside(i.y2,i.height))throw new IllegalArgumentException();
        return i;
    }
    String wire(){
        String name=PREFIX+kind.name().toLowerCase(java.util.Locale.ROOT);
        switch(kind){
            case TAP: case HOLD: return name+":"+width+":"+height+":"+x1+":"+y1;
            case SWIPE: return name+":"+width+":"+height+":"+x1+":"+y1+":"+x2+":"+y2+":"+millis;
            case TYPE: case OPEN: return name+":"+text;
            default: return name;
        }
    }
    static boolean looksLikeInput(String message){return message.startsWith(PREFIX);}
    /** Null for anything that is not exactly one well-formed command. */
    static RemoteInput parse(String message){
        if(message==null||!looksLikeInput(message))return null;
        String body=message.substring(PREFIX.length());
        if(body.startsWith("type:")){
            RemoteInput typed=type(body.substring(5));
            return typed!=null&&typed.wire().equals(message)?typed:null;
        }
        if(body.startsWith("open:")){
            for(App a:App.values())if(a.wire().equals(body.substring(5)))return open(a);
            return null;
        }
        String[] p=body.split(":",-1);
        int[] n=new int[p.length-1];
        for(int i=0;i<n.length;i++){
            if(!NUMBER.matcher(p[i+1]).matches())return null;
            n[i]=Integer.parseInt(p[i+1]);
        }
        try{
            switch(p[0]){
                case "tap": return n.length==4?touch(Kind.TAP,n[0],n[1],n[2],n[3]):null;
                case "hold": return n.length==4?touch(Kind.HOLD,n[0],n[1],n[2],n[3]):null;
                case "swipe": return n.length==7?swipe(n[0],n[1],n[2],n[3],n[4],n[5],n[6]):null;
                case "back": return n.length==0?key(Kind.BACK):null;
                case "home": return n.length==0?key(Kind.HOME):null;
                case "recents": return n.length==0?key(Kind.RECENTS):null;
                case "notifications": return n.length==0?key(Kind.NOTIFICATIONS):null;
                case "enter": return n.length==0?key(Kind.ENTER):null;
                case "delete": return n.length==0?key(Kind.DELETE):null;
                default: return null;
            }
        }catch(IllegalArgumentException e){return null;}
    }
}
