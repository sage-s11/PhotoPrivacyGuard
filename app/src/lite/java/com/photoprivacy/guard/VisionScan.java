package com.photoprivacy.guard;
import android.content.Context;
/** Dependency-free build: no OCR or QR library is linked. */
final class VisionScan {
    static boolean available(){return false;}
    static Sanitizer.Result apply(Context c,Sanitizer.Result r,Sanitizer.Rules rules){return r;}
}
