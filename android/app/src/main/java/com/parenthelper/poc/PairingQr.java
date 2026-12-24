package com.parenthelper.poc;

import android.graphics.Bitmap;
import com.google.zxing.BarcodeFormat;
import com.google.zxing.MultiFormatWriter;
import com.journeyapps.barcodescanner.BarcodeEncoder;
import java.util.Locale;

/** Only a short-lived ParentHelper invite is encoded. Never encodes device credentials. */
final class PairingQr {
    private static final String PREFIX="parenthelper:pair:";
    private PairingQr(){}
    static boolean valid(String code){return code!=null&&code.matches("[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{12}");}
    static String parse(String payload){
        if(payload==null||!payload.startsWith(PREFIX))return "";
        String code=payload.substring(PREFIX.length());
        return valid(code)?code:"";
    }
    static String manual(String value){return value==null?"":value.replace(" ","").replace("-","").toUpperCase(Locale.ROOT);}
    static Bitmap image(String code){
        if(!valid(code))throw new IllegalArgumentException("Invalid invite");
        try{return new BarcodeEncoder().createBitmap(new MultiFormatWriter().encode(PREFIX+code,BarcodeFormat.QR_CODE,600,600));}
        catch(com.google.zxing.WriterException e){throw new IllegalArgumentException("Cannot create invite",e);}
    }
}
