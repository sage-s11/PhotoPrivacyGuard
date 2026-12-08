package com.photoprivacy.guard;
import android.content.Context;
final class VisionTestHook {static void run(Context c)throws Exception{throw new AssertionError("Vision tests must not run in Lite");}}
