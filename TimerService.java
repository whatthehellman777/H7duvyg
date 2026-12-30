package com.tag.timer;

import android.app.*;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.IntentFilter;
import android.view.View;
import android.content.Intent;
import android.content.pm.ServiceInfo;
import android.content.res.Configuration;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.widget.LinearLayout;
import android.hardware.display.DisplayManager;
import android.hardware.display.VirtualDisplay;
import android.media.AudioAttributes;
import android.media.AudioFormat;
import android.media.AudioPlaybackCaptureConfiguration;
import android.media.AudioRecord;
import android.media.Image;
import android.media.ImageReader;
import android.media.projection.MediaProjection;
import android.media.projection.MediaProjectionManager;
import android.os.*;
import android.util.DisplayMetrics;
import android.view.*;
import android.widget.TextView;
import java.nio.ByteBuffer;
import java.util.ArrayDeque;
import java.util.Locale;

public class TimerService extends Service {
    // Lower TINT and JUMP if flashes are missed, raise them if there are false ones
    static final int TINT = 30, JUMP = 25;
    static final long COOLDOWN = 1200;

    // Sound match needed, 0 to 1. Lower it if real tags are missed.
    static final double MATCH = 0.6;
    static final long PAIR = 700;       // flash and sound must be this close (ms)
    static final int N = 512, HOP = 256, FRAMES = 18, BANDS = 20;
    static final int[] EDGES = {4, 5, 6, 7, 9, 11, 14, 17, 21, 26, 32, 39, 49, 60, 74, 91, 111, 137, 169, 208, 256};
    // Fingerprint of the tag sound
    static final String[] SOUND = {
            "-0.0012 0.0364 0.0425 0.0351 0.0044 -0.0214 -0.0210 -0.0108 -0.0675 -0.0808 -0.0900 -0.0587 -0.0259 -0.0510 -0.0802 -0.0455 -0.0424 -0.0605 -0.0594 -0.0690",
            "0.0578 0.0988 0.1064 0.0873 0.0510 0.0096 0.0197 0.0357 -0.0262 -0.0328 -0.0511 -0.0120 0.0182 -0.0087 -0.0250 0.0027 -0.0009 -0.0174 -0.0121 -0.0301",
            "0.0427 0.1131 0.1103 0.0689 0.0283 -0.0063 0.0268 0.0354 -0.0462 -0.0246 -0.0575 -0.0114 0.0134 -0.0171 -0.0078 -0.0018 -0.0006 -0.0123 -0.0015 -0.0179",
            "0.0714 0.1176 0.1050 0.0324 -0.0068 -0.0054 0.0258 0.0179 -0.0491 -0.0143 -0.0567 0.0075 0.0171 -0.0020 -0.0177 0.0088 0.0102 -0.0013 0.0047 0.0072",
            "0.0769 0.1150 0.1042 0.0621 0.0444 0.0509 0.0170 0.0471 0.0403 0.0089 0.0181 0.0306 0.0365 0.0246 0.0416 0.0238 0.0298 0.0264 0.0371 0.0193",
            "0.0333 0.0846 0.0829 0.0888 0.0946 0.1004 0.0329 -0.0035 0.0130 0.0394 0.0153 0.0162 0.0384 0.0152 0.0157 0.0170 0.0257 0.0283 0.0385 0.0210",
            "0.0273 0.0403 0.0384 0.0958 0.0830 0.0721 0.0397 0.0634 0.0481 0.0449 0.0475 0.0365 0.0518 0.0301 0.0438 0.0338 0.0504 0.0375 0.0393 0.0221",
            "0.0115 0.0140 0.0585 0.0601 0.0634 0.0799 0.0507 0.0325 0.0383 0.0151 0.0187 0.0011 0.0489 0.0148 0.0277 0.0213 0.0225 0.0321 0.0217 0.0133",
            "-0.0539 -0.0206 0.0357 0.0832 0.0690 0.0706 0.0143 0.0452 0.0580 0.0364 0.0749 0.0222 0.0282 0.0453 0.0152 0.0211 0.0329 0.0306 0.0245 0.0165",
            "0.0028 -0.0568 0.0141 0.0303 0.0211 0.0383 0.0342 0.0456 0.0700 -0.0133 -0.0066 0.0055 0.0042 0.0362 0.0054 -0.0069 0.0361 0.0364 0.0135 0.0191",
            "-0.0607 -0.0313 0.0030 0.0096 0.0358 0.0295 -0.0127 0.0109 0.0776 -0.0012 -0.0011 0.0466 -0.0038 0.0550 0.0007 0.0040 0.0444 0.0452 0.0138 0.0163",
            "-0.0393 -0.0227 -0.0103 -0.0208 -0.0141 -0.0106 -0.0043 -0.0067 0.0608 -0.0058 -0.0081 0.0768 0.0254 0.0486 -0.0018 0.0046 0.0502 0.0402 0.0253 0.0236",
            "-0.1085 -0.0664 -0.0419 -0.0215 -0.0295 -0.0704 -0.0665 -0.0105 0.0310 -0.0242 -0.0072 0.1062 0.0147 0.0113 -0.0225 -0.0031 0.0445 0.0530 0.0057 0.0407",
            "-0.0905 -0.0702 -0.0814 -0.0404 -0.0430 -0.0769 -0.0852 -0.0238 -0.0259 -0.0510 -0.0214 0.1070 0.0294 0.0034 -0.0213 -0.0083 0.0620 0.0548 0.0190 0.0391",
            "-0.1118 -0.0571 -0.0470 -0.0596 -0.0385 -0.0985 -0.0795 -0.0369 -0.0482 -0.0611 -0.0468 0.0850 0.0250 -0.0085 -0.0318 -0.0255 0.0521 0.0436 0.0154 0.0260",
            "-0.0780 -0.0577 -0.0479 -0.0792 -0.1074 -0.1008 -0.0773 -0.0566 -0.0689 -0.0751 -0.0590 0.0663 0.0200 -0.0320 -0.0570 -0.0334 0.0279 0.0121 0.0031 -0.0055",
            "-0.1188 -0.0977 -0.0849 -0.0852 -0.0812 -0.1241 -0.0919 -0.0825 -0.1040 -0.1114 -0.0771 -0.0027 0.0092 -0.0683 -0.0692 -0.0538 -0.0062 -0.0124 -0.0086 -0.0470",
            "-0.1066 -0.0855 -0.1087 -0.1057 -0.1154 -0.1089 -0.1035 -0.0980 -0.1226 -0.1155 -0.1214 -0.0151 -0.0579 -0.0710 -0.0970 -0.0825 -0.0181 -0.0732 -0.0235 -0.0776"};

    // Free For All: sound fingerprints and state
    static final double FFA_MATCH = 0.65;
    static final int FFA_FRAMES = 22;
    static final String[] MY_POINT = {
            "-0.0825 -0.0582 -0.0367 -0.0293 -0.0400 -0.0697 -0.0727 -0.0615 -0.0756 -0.0959 -0.1036 -0.1034 -0.0795 -0.0718 -0.1015 -0.0878 -0.0925 -0.0877 -0.0924 -0.0965",
            "-0.0212 0.0267 0.0531 0.0465 0.0349 -0.0046 -0.0077 0.0097 -0.0096 -0.0392 -0.0571 -0.0335 -0.0166 -0.0049 -0.0475 -0.0192 -0.0246 -0.0196 -0.0280 -0.0375",
            "0.0288 0.0678 0.0938 0.0874 0.0543 0.0145 -0.0154 0.0376 -0.0076 -0.0185 -0.0236 -0.0093 0.0067 0.0038 -0.0297 -0.0020 -0.0041 0.0023 -0.0109 -0.0133",
            "0.0010 0.0792 0.0964 0.0695 0.0252 -0.0103 -0.0215 0.0341 -0.0213 -0.0115 -0.0181 0.0002 0.0138 0.0086 -0.0179 -0.0037 0.0013 -0.0016 -0.0060 0.0005",
            "-0.0317 0.0766 0.0955 0.0729 0.0375 0.0239 0.0065 0.0301 -0.0079 -0.0169 -0.0150 0.0071 0.0136 0.0135 -0.0229 -0.0036 0.0100 0.0075 0.0046 0.0008",
            "-0.0009 0.0676 0.0808 0.0557 0.0453 0.0469 -0.0004 0.0141 -0.0129 -0.0074 0.0126 0.0268 0.0282 0.0469 0.0392 0.0282 0.0126 0.0144 0.0090 0.0022",
            "-0.0347 0.0341 0.0452 0.0054 0.0354 0.0545 0.0073 0.0396 -0.0007 0.0301 0.0564 0.0363 0.0658 0.0664 0.0700 0.0629 0.0241 0.0171 0.0193 0.0059",
            "-0.0031 0.0004 0.0067 0.0116 0.0227 0.0862 0.0532 0.0028 0.0198 0.0292 0.0389 0.0491 0.0527 0.0703 0.0516 0.0455 0.0263 0.0193 0.0152 0.0163",
            "-0.0394 -0.0544 -0.0254 0.0182 0.0146 0.0582 0.0867 0.0272 0.0497 0.0387 0.0235 0.0676 0.0610 0.0624 0.0595 0.0480 0.0238 0.0066 0.0253 0.0194",
            "-0.0281 -0.0313 -0.0174 0.0029 0.0029 0.0353 0.0828 0.0156 0.0615 0.0635 0.0249 0.0655 0.0400 0.0706 0.0563 0.0822 0.0567 0.0499 0.0543 0.0394",
            "-0.0153 -0.0170 -0.0071 -0.0012 -0.0343 -0.0119 0.0826 0.0761 0.0476 0.0519 0.0473 0.0518 0.0678 0.0710 0.0568 0.0731 0.0592 0.0544 0.0595 0.0534",
            "-0.0126 0.0102 0.0004 0.0183 0.0177 0.0044 0.1021 0.1033 0.0355 0.0199 0.0010 0.0443 0.0757 0.0481 0.0312 0.0517 0.0245 0.0512 0.0230 0.0170",
            "-0.0463 -0.0003 0.0140 0.0191 -0.0085 -0.0231 0.1024 0.0843 -0.0006 -0.0027 -0.0015 0.0263 0.0780 0.0177 0.0005 0.0083 0.0131 0.0563 -0.0039 0.0157",
            "-0.0343 0.0167 0.0306 0.0204 -0.0123 0.0595 0.1032 0.0307 -0.0160 0.0030 -0.0142 -0.0044 0.0800 0.0206 -0.0108 0.0008 -0.0032 0.0517 -0.0027 0.0048",
            "-0.0148 0.0167 0.0100 0.0255 0.0127 0.1018 0.1080 0.0286 0.0111 0.0189 -0.0282 -0.0109 0.0591 0.0141 -0.0039 0.0095 -0.0132 0.0347 -0.0146 -0.0112",
            "0.0032 0.0126 -0.0097 0.0063 0.0099 0.0821 0.0383 0.0286 0.0007 -0.0131 -0.0580 -0.0287 0.0134 0.0011 -0.0223 -0.0171 -0.0341 -0.0058 -0.0332 -0.0381",
            "0.0104 0.0305 0.0276 0.0290 0.0229 0.0515 0.0463 0.0054 -0.0333 -0.0586 -0.0691 -0.0578 -0.0302 -0.0159 -0.0471 -0.0306 -0.0546 -0.0565 -0.0594 -0.0582",
            "-0.0260 -0.0187 -0.0028 0.0531 0.0586 0.0415 0.0238 0.0018 -0.0515 -0.0487 -0.0802 -0.0536 -0.0396 -0.0288 -0.0558 -0.0380 -0.0627 -0.0668 -0.0708 -0.0748",
            "-0.0460 -0.0317 -0.0098 0.0355 0.0548 0.0278 -0.0071 -0.0225 -0.0533 -0.0589 -0.0716 -0.0578 -0.0331 -0.0403 -0.0380 -0.0353 -0.0668 -0.0870 -0.0916 -0.0955",
            "-0.0244 0.0089 0.0146 0.0352 0.0247 0.0134 -0.0066 -0.0263 -0.0535 -0.0682 -0.0903 -0.0655 -0.0459 -0.0485 -0.0456 -0.0441 -0.0640 -0.1049 -0.1040 -0.1080",
            "-0.0036 0.0045 0.0134 0.0217 -0.0007 -0.0190 -0.0040 -0.0276 -0.0926 -0.0939 -0.0888 -0.0660 -0.0560 -0.0537 -0.0430 -0.0470 -0.0756 -0.1101 -0.1101 -0.1107",
            "-0.0220 -0.0937 -0.0173 0.0007 -0.0186 -0.0111 -0.0478 -0.0247 -0.0626 -0.0791 -0.0827 -0.0605 -0.0550 -0.0418 -0.0498 -0.0490 -0.0718 -0.1110 -0.1109 -0.1110"};
    static final String[] THEIR_POINT = {
            "-0.0605 -0.0717 -0.0265 0.0075 0.0270 0.0090 0.0190 0.0193 -0.0374 -0.0537 -0.0792 -0.0903 -0.0905 -0.0843 -0.0787 -0.0618 -0.0592 -0.0567 -0.0476 -0.0454",
            "-0.0400 0.0102 0.0335 0.0351 0.0539 0.0756 0.0867 0.0657 0.0238 -0.0142 -0.0478 -0.0583 -0.0585 -0.0655 -0.0270 -0.0159 -0.0135 -0.0129 -0.0003 0.0067",
            "-0.0227 0.0039 -0.0083 0.0504 0.0611 0.0779 0.0846 0.0766 0.0201 0.0047 -0.0521 -0.0452 -0.0518 -0.0402 -0.0304 -0.0026 -0.0029 -0.0139 0.0143 0.0116",
            "-0.0714 -0.0402 0.0139 0.0598 0.0882 0.0894 0.1004 0.0817 0.0050 -0.0137 -0.0454 -0.0403 -0.0521 -0.0581 -0.0033 -0.0014 -0.0068 -0.0030 0.0060 0.0230",
            "-0.0921 -0.0364 -0.0368 0.0451 0.0861 0.0793 0.0606 0.0545 0.0201 -0.0029 -0.0436 -0.0590 -0.0634 -0.0547 -0.0232 -0.0157 -0.0124 -0.0074 0.0001 0.0137",
            "-0.0762 -0.0495 -0.0052 0.0495 0.0523 0.0607 0.0564 0.0428 0.0132 -0.0204 -0.0288 -0.0594 -0.0709 -0.0463 -0.0359 -0.0166 -0.0108 -0.0147 0.0045 0.0167",
            "-0.0598 -0.0855 -0.0242 0.0350 0.0660 0.0558 0.0625 0.0712 0.0075 -0.0058 -0.0469 -0.0606 -0.0727 -0.0582 -0.0344 -0.0136 -0.0005 -0.0006 0.0046 0.0153",
            "-0.0754 -0.0482 0.0055 0.0468 0.0865 0.0670 0.0528 0.0461 -0.0099 -0.0230 -0.0542 -0.0640 -0.0805 -0.0631 -0.0453 -0.0209 -0.0208 -0.0229 -0.0074 0.0063",
            "-0.0819 -0.0513 0.0023 0.0535 0.0706 0.0636 0.0716 0.0339 0.0045 -0.0336 -0.0552 -0.0723 -0.0675 -0.0711 -0.0381 -0.0165 -0.0286 -0.0189 -0.0170 -0.0037",
            "-0.0611 -0.0246 0.0076 0.0068 0.0543 0.0896 0.0532 0.0218 -0.0066 -0.0500 -0.0636 -0.0681 -0.0813 -0.0812 -0.0482 -0.0157 -0.0198 -0.0304 -0.0229 -0.0159",
            "-0.0943 -0.0722 -0.0322 0.0309 0.0552 0.0766 0.0501 0.0168 0.0039 -0.0350 -0.0652 -0.0677 -0.0806 -0.0700 -0.0495 -0.0274 -0.0300 -0.0434 -0.0181 -0.0113",
            "-0.0804 -0.0537 -0.0598 0.0269 0.0393 0.0533 0.0460 0.0370 -0.0281 -0.0152 -0.0580 -0.0744 -0.0787 -0.0768 -0.0427 -0.0203 -0.0317 -0.0317 -0.0274 -0.0182",
            "-0.0940 -0.0514 -0.0008 0.0276 0.0587 0.0711 0.0541 0.0400 -0.0292 -0.0166 -0.0647 -0.0800 -0.0906 -0.0824 -0.0559 -0.0315 -0.0311 -0.0396 -0.0322 -0.0190",
            "-0.0672 -0.0891 -0.0338 -0.0039 0.0449 0.0366 0.0482 0.0260 -0.0331 -0.0387 -0.0623 -0.0893 -0.0852 -0.0823 -0.0614 -0.0255 -0.0429 -0.0636 -0.0414 -0.0290",
            "-0.0812 -0.0537 -0.0309 0.0398 0.0379 0.0342 0.0337 0.0377 0.0081 -0.0048 -0.0030 -0.0031 -0.0080 -0.0125 -0.0213 -0.0384 -0.0236 -0.0130 -0.0034 -0.0425",
            "0.0200 0.0382 0.0636 0.1151 0.0970 0.0947 0.0550 0.0397 0.0579 0.0516 0.0372 0.0395 0.0279 0.0420 0.0439 0.0230 0.0380 0.0351 0.0517 0.0293",
            "-0.0245 0.0332 0.0446 0.1000 0.0852 0.0674 0.0529 0.0878 0.0649 0.0404 0.0449 0.0547 0.0483 0.0509 0.0522 0.0443 0.0432 0.0551 0.0542 0.0525",
            "0.0306 0.0482 0.0718 0.0830 0.0487 0.0413 0.0610 0.0418 0.0645 0.0762 0.0628 0.0561 0.0578 0.0373 0.0578 0.0560 0.0525 0.0577 0.0546 0.0468",
            "-0.0200 0.0174 0.0594 0.0953 0.0662 0.0472 0.0477 0.0540 0.0327 0.0394 0.0207 0.0277 0.0286 0.0270 0.0149 0.0278 0.0262 0.0393 0.0396 0.0305",
            "-0.0636 0.0257 0.0552 0.0554 0.0554 0.0545 0.0379 0.0303 0.0226 0.0256 -0.0030 -0.0001 0.0136 0.0034 0.0066 0.0073 0.0174 0.0328 0.0174 0.0029",
            "0.0087 -0.0254 -0.0149 0.0336 0.0601 0.0604 0.0309 0.0216 0.0146 -0.0050 -0.0143 -0.0033 -0.0177 -0.0318 -0.0213 -0.0049 -0.0045 0.0319 -0.0060 -0.0141",
            "-0.0370 -0.0417 -0.0080 0.0013 -0.0030 0.0063 -0.0032 -0.0055 -0.0108 -0.0255 -0.0452 -0.0254 -0.0400 -0.0385 -0.0252 -0.0146 -0.0099 0.0296 -0.0166 -0.0322"};
    private boolean ffa;
    private final int[] points = new int[2];
    private final long[] soundAt = {-10000, -10000};    // 0 = my sound, 1 = theirs
    private final long[] soundDone = {-10000, -10000};
    private long whiteAt = -10000;

    private volatile long lastSound = -10000;
    private volatile double bestScore;
    private volatile long bestAt;
    private volatile boolean heard;
    private volatile Thread listener;
    private final long[] flashAt = {-10000, -10000};

    private final Handler handler = new Handler(Looper.getMainLooper());
    private final ArrayDeque<int[][]> history = new ArrayDeque<>();
    private MediaProjection projection;
    private VirtualDisplay display;
    private ImageReader reader;
    private LinearLayout overlay;
    private TextView youView, themView, sessionView, button, scoreView;
    private boolean running, paused;
    private TextView pauseButton;
    private long session;
    private int[][] latest;
    private int state = -1;              // 0 = you are runner, 1 = they are
    private final long[] total = new long[2];
    private long lastTick, lastFlash;

    @Override public IBinder onBind(Intent i) { return null; }

    @Override
    public int onStartCommand(Intent intent, int flags, int id) {
        if (intent == null) return START_NOT_STICKY;
        boolean wantFfa = intent.getBooleanExtra("ffa", false);
        if (overlay != null && wantFfa != ffa) closeOverlay();   // switched gamemode
        if (projection != null) return START_NOT_STICKY;
        ffa = wantFfa;
        NotificationManager nm = getSystemService(NotificationManager.class);
        nm.createNotificationChannel(new NotificationChannel("t", "Tag Timer", NotificationManager.IMPORTANCE_LOW));
        Notification n = new Notification.Builder(this, "t")
                .setContentTitle("Tag Timer is running")
                .setSmallIcon(android.R.drawable.ic_media_play).build();
        if (Build.VERSION.SDK_INT >= 29)
            startForeground(1, n, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PROJECTION);
        else startForeground(1, n);

        projection = getSystemService(MediaProjectionManager.class)
                .getMediaProjection(intent.getIntExtra("code", 0), intent.getParcelableExtra("data"));
        final MediaProjection mine = projection;
        projection.registerCallback(new MediaProjection.Callback() {
            @Override public void onStop() {   // e.g. the screen locked
                if (projection != mine) return;
                pause();
                releaseCapture();
            }
        }, handler);
        setupCapture();
        startListening();
        if (overlay == null) {
            showOverlay();
            registerReceiver(screenOff, new IntentFilter(Intent.ACTION_SCREEN_OFF));
            lastTick = SystemClock.elapsedRealtime();
            handler.post(tick);
        } else if (running) {       // capture allowed again after RESUME
            flashAt[0] = flashAt[1] = -10000;
            paused = false;
            refresh();
        } else {
            start();
        }
        return START_NOT_STICKY;
    }

    private void closeOverlay() {
        handler.removeCallbacks(tick);
        hideScore();
        unregisterReceiver(screenOff);
        getSystemService(WindowManager.class).removeView(overlay);
        overlay = null;
        releaseCapture();
        running = paused = false;
        state = -1;
        session = 0;
        total[0] = total[1] = 0;
        points[0] = points[1] = 0;
    }

    private void setupCapture() {
        DisplayMetrics m = new DisplayMetrics();
        getSystemService(DisplayManager.class).getDisplay(Display.DEFAULT_DISPLAY).getRealMetrics(m);
        int w = m.widthPixels / 4, h = m.heightPixels / 4;
        ImageReader old = reader;
        reader = ImageReader.newInstance(w, h, PixelFormat.RGBA_8888, 2);
        if (display == null) {
            display = projection.createVirtualDisplay("tag", w, h, m.densityDpi,
                    DisplayManager.VIRTUAL_DISPLAY_FLAG_AUTO_MIRROR, reader.getSurface(), null, handler);
        } else {
            display.resize(w, h, m.densityDpi);
            display.setSurface(reader.getSurface());
        }
        if (old != null) old.close();
        latest = null;
        history.clear();
    }

    @Override
    public void onConfigurationChanged(Configuration c) {  // screen rotated
        super.onConfigurationChanged(c);
        if (projection != null) setupCapture();
    }

    private void startListening() {
        if (Build.VERSION.SDK_INT < 29) return;
        AudioPlaybackCaptureConfiguration config = new AudioPlaybackCaptureConfiguration.Builder(projection)
                .addMatchingUsage(AudioAttributes.USAGE_GAME)
                .addMatchingUsage(AudioAttributes.USAGE_MEDIA)
                .addMatchingUsage(AudioAttributes.USAGE_UNKNOWN).build();
        AudioRecord record = new AudioRecord.Builder()
                .setAudioPlaybackCaptureConfig(config)
                .setAudioFormat(new AudioFormat.Builder()
                        .setEncoding(AudioFormat.ENCODING_PCM_16BIT)
                        .setSampleRate(16000)
                        .setChannelMask(AudioFormat.CHANNEL_IN_MONO).build())
                .setBufferSizeInBytes(16000).build();
        listener = new Thread(() -> listen(record));
        listener.start();
    }

    private void listen(AudioRecord record) {
        String[][] sounds = ffa ? new String[][]{MY_POINT, THEIR_POINT} : new String[][]{SOUND};
        final int frames = ffa ? FFA_FRAMES : FRAMES;
        boolean isFfa = ffa;
        double[][][] want = new double[sounds.length][frames][BANDS];
        for (int k = 0; k < sounds.length; k++) for (int t = 0; t < frames; t++) {
            String[] v = sounds[k][t].split(" ");
            for (int b = 0; b < BANDS; b++) want[k][t][b] = Double.parseDouble(v[b]);
        }
        long[] lastHit = {-10000, -10000};
        short[] chunk = new short[HOP];
        double[] window = new double[N], re = new double[N], im = new double[N];
        double[][] ring = new double[frames][BANDS];
        int count = 0;
        record.startRecording();
        while (listener == Thread.currentThread()) {
            if (record.read(chunk, 0, HOP) != HOP) break;
            System.arraycopy(window, HOP, window, 0, N - HOP);
            for (int i = 0; i < HOP; i++) {
                window[N - HOP + i] = chunk[i] / 32768.0;
                if (chunk[i] != 0) heard = true;
            }
            for (int i = 0; i < N; i++) {
                re[i] = window[i] * (0.5 - 0.5 * Math.cos(2 * Math.PI * i / N));
                im[i] = 0;
            }
            fft(re, im);
            double[] row = ring[count % frames];
            for (int b = 0; b < BANDS; b++) {
                double sum = 1e-2;
                for (int k = EDGES[b]; k < EDGES[b + 1]; k++) sum += re[k] * re[k] + im[k] * im[k];
                row[b] = Math.log10(sum);
            }
            if (++count < frames) continue;
            double mean = 0;
            for (double[] r : ring) for (double v : r) mean += v;
            mean /= frames * BANDS;
            long now = SystemClock.elapsedRealtime();
            for (int k = 0; k < want.length; k++) {
                double dot = 0, power = 0;
                for (int t = 0; t < frames; t++) for (int b = 0; b < BANDS; b++) {
                    double v = ring[(count + t) % frames][b] - mean;
                    dot += v * want[k][t][b];
                    power += v * v;
                }
                double score = dot / (Math.sqrt(power) + 1e-9);
                if (!isFfa) {
                    if (score > MATCH) lastSound = now;
                } else if (score > FFA_MATCH) {
                    if (now - lastHit[k] > 700) soundAt[k] = now;    // one hit per sound
                    lastHit[k] = now;
                }
            }
        }
        record.release();
    }

    private static void fft(double[] re, double[] im) {
        int n = re.length;
        for (int i = 1, j = 0; i < n; i++) {
            int bit = n >> 1;
            for (; (j & bit) != 0; bit >>= 1) j ^= bit;
            j ^= bit;
            if (i < j) {
                double a = re[i]; re[i] = re[j]; re[j] = a;
                a = im[i]; im[i] = im[j]; im[j] = a;
            }
        }
        for (int len = 2; len <= n; len <<= 1) {
            double angle = -2 * Math.PI / len;
            for (int i = 0; i < n; i += len) {
                for (int k = 0; k < len / 2; k++) {
                    double c = Math.cos(angle * k), s = Math.sin(angle * k);
                    int a = i + k, b = a + len / 2;
                    double x = re[b] * c - im[b] * s, y = re[b] * s + im[b] * c;
                    re[b] = re[a] - x; im[b] = im[a] - y;
                    re[a] += x; im[a] += y;
                }
            }
        }
    }

    private int dp(int v) {
        return Math.round(v * getResources().getDisplayMetrics().density);
    }

    private GradientDrawable rounded(int color) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(color);
        d.setCornerRadius(dp(14));
        return d;
    }

    private TextView label(int size, int color) {
        TextView v = new TextView(this);
        v.setTextSize(size);
        v.setTextColor(color);
        v.setTypeface(Typeface.DEFAULT_BOLD);
        v.setGravity(Gravity.CENTER);
        v.setPadding(dp(10), dp(2), dp(10), dp(2));
        return v;
    }

    private WindowManager.LayoutParams params(int flags) {
        return new WindowManager.LayoutParams(-2, -2,
                WindowManager.LayoutParams.TYPE_APPLICATION_OVERLAY,
                WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE | flags, PixelFormat.TRANSLUCENT);
    }

    private void showOverlay() {
        overlay = new LinearLayout(this);
        LinearLayout panel = new LinearLayout(this);
        panel.setOrientation(LinearLayout.VERTICAL);
        panel.setBackground(rounded(0xDD15151C));
        panel.setPadding(dp(6), dp(6), dp(6), dp(6));
        youView = label(16, Color.WHITE);
        themView = label(16, Color.WHITE);
        sessionView = label(12, 0xFFAAAAB5);
        panel.addView(youView, -1, -2);
        panel.addView(themView, -1, -2);
        panel.addView(sessionView, -1, -2);
        panel.setOnLongClickListener(v -> { stopSelf(); return true; });

        button = label(16, Color.WHITE);
        button.setMinWidth(dp(76));
        button.setOnClickListener(v -> {
            if (running) end();
            else if (projection == null) askCapture();
            else start();
        });
        TextView close = label(16, Color.WHITE);
        close.setText("✕");
        close.setBackground(rounded(0xDD15151C));
        close.setOnClickListener(v -> stopSelf());
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(dp(40), -1);
        left.rightMargin = dp(6);
        overlay.addView(close, left);
        overlay.addView(panel, -2, -2);
        LinearLayout.LayoutParams side = new LinearLayout.LayoutParams(-2, -1);
        side.leftMargin = dp(6);
        overlay.addView(button, side);
        pauseButton = label(14, Color.WHITE);
        pauseButton.setMinWidth(dp(84));
        pauseButton.setBackground(rounded(0xFF3A6FD8));
        pauseButton.setOnClickListener(v -> {
            if (!paused) pause();
            else if (projection == null) askCapture();
            else { paused = false; refresh(); }
        });
        LinearLayout.LayoutParams side2 = new LinearLayout.LayoutParams(-2, -1);
        side2.leftMargin = dp(6);
        overlay.addView(pauseButton, side2);

        WindowManager.LayoutParams p = params(0);
        p.gravity = Gravity.TOP | Gravity.CENTER_HORIZONTAL;
        p.y = dp(20);
        refresh();
        getSystemService(WindowManager.class).addView(overlay, p);
    }

    private void start() {
        hideScore();
        total[0] = total[1] = 0;
        points[0] = points[1] = 0;
        soundDone[0] = soundAt[0];
        soundDone[1] = soundAt[1];
        whiteAt = -10000;
        session = 0;
        state = -1;
        flashAt[0] = flashAt[1] = -10000;
        lastSound = -10000;
        lastFlash = 0;
        lastTick = SystemClock.elapsedRealtime();
        running = true;
        paused = false;
        refresh();
    }

    private void end() {
        long now = SystemClock.elapsedRealtime();
        count(now);
        running = false;
        paused = false;
        refresh();
        showScore();
        saveMatch();
    }

    private void saveMatch() {
        if (session <= 0) return;
        android.content.SharedPreferences prefs = getSharedPreferences("tag", MODE_PRIVATE);
        try {
            org.json.JSONArray all = new org.json.JSONArray(prefs.getString("matches", "[]"));
            all.put(new org.json.JSONObject()
                    .put("mode", ffa ? "ffa" : "classic")
                    .put("time", System.currentTimeMillis())
                    .put("you", ffa ? points[0] : Math.round(total[0] * 100.0 / session))
                    .put("them", ffa ? points[1] : Math.round(total[1] * 100.0 / session))
                    .put("youMs", ffa ? points[0] : total[0])
                    .put("themMs", ffa ? points[1] : total[1]));
            prefs.edit().putString("matches", all.toString()).apply();
        } catch (org.json.JSONException ignored) { }
    }

    // adds the time since the last call, unless stopped or paused
    private void count(long now) {
        if (running && !paused) {
            session += now - lastTick;
            if (state >= 0) total[state] += now - lastTick;
        }
        lastTick = now;
    }

    private void pause() {
        if (!running || paused) return;
        count(SystemClock.elapsedRealtime());
        paused = true;
        refresh();
    }

    private final BroadcastReceiver screenOff = new BroadcastReceiver() {
        @Override public void onReceive(Context context, Intent intent) { pause(); }
    };

    private void askCapture() {
        startActivity(new Intent(this, MainActivity.class).putExtra("resume", true).putExtra("ffa", ffa)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK));
    }

    private void releaseCapture() {
        MediaProjection old = projection;
        projection = null;
        listener = null;
        if (display != null) display.release();
        display = null;
        if (reader != null) reader.close();
        reader = null;
        latest = null;
        history.clear();
        if (old != null) old.stop();
    }

    private final Runnable removeScore = this::hideScore;

    private void showScore() {
        if (session <= 0) return;
        scoreView = label(64, Color.RED);
        scoreView.setText(ffa ? points[0] + " - " + points[1]
                : Math.round(total[0] * 100.0 / session) + " - " + Math.round(total[1] * 100.0 / session));
        scoreView.setShadowLayer(dp(6), 0, 0, Color.BLACK);
        WindowManager.LayoutParams p = params(WindowManager.LayoutParams.FLAG_NOT_TOUCHABLE);
        p.gravity = Gravity.CENTER;
        p.alpha = 0.8f;    // lets touches pass through to the game
        getSystemService(WindowManager.class).addView(scoreView, p);
        handler.postDelayed(removeScore, 5000);
    }

    private void hideScore() {
        handler.removeCallbacks(removeScore);
        if (scoreView != null) getSystemService(WindowManager.class).removeView(scoreView);
        scoreView = null;
    }

    private void row(TextView v, String text, boolean active) {
        v.setText(text);
        v.setTextColor(active ? Color.BLACK : Color.WHITE);
        v.setBackground(active ? rounded(0xFFFFD60A) : null);
    }

    private void refresh() {
        row(youView, "You  " + (ffa ? String.valueOf(points[0]) : fmt(total[0])), running && !paused && state == 0);
        row(themView, "Them  " + (ffa ? String.valueOf(points[1]) : fmt(total[1])), running && !paused && state == 1);
        sessionView.setText("Session  " + fmt(session));
        pauseButton.setVisibility(running ? View.VISIBLE : View.GONE);
        pauseButton.setText(paused ? "RESUME" : "PAUSE");
        String want = running ? "END" : "START";
        if (!want.contentEquals(button.getText())) {
            button.setText(want);
            button.setBackground(rounded(running ? 0xFFD93636 : 0xFF23A455));
        }
    }

    private int[][] corners(Image img) {
        Image.Plane plane = img.getPlanes()[0];
        ByteBuffer buf = plane.getBuffer();
        int row = plane.getRowStride(), px = plane.getPixelStride(), size = 4, inset = 2;
        int[] xs = {inset, img.getWidth() - inset - size};
        int[] ys = {inset, img.getHeight() - inset - size};
        int[][] out = new int[4][3];
        int i = 0;
        for (int y0 : ys) for (int x0 : xs) {
            for (int y = y0; y < y0 + size; y++) for (int x = x0; x < x0 + size; x++)
                for (int c = 0; c < 3; c++) out[i][c] += buf.get(y * row + x * px + c) & 0xFF;
            for (int c = 0; c < 3; c++) out[i][c] /= size * size;
            i++;
        }
        return out;
    }

    private int detect(int[][] now, int[][] old) {
        for (int s = 0; s < 2; s++) {
            int main = s == 0 ? 2 : 0, other = 2 - main, sign = s == 0 ? -1 : 1;
            int tinted = 0, jumped = 0;
            for (int i = 0; i < 4; i++) {
                if (now[i][main] - Math.max(now[i][1], now[i][other]) > TINT) tinted++;
                if (sign * ((now[i][0] - now[i][2]) - (old[i][0] - old[i][2])) > JUMP) jumped++;
            }
            if (tinted >= 3 && jumped >= 2) return s;
        }
        return -1;
    }

    private String fmt(long ms) {
        return String.format(Locale.US, "%d:%04.1f", ms / 60000, (ms % 60000) / 1000.0);
    }

    // all four corners suddenly bright white
    private boolean white(int[][] now, int[][] old) {
        for (int i = 0; i < 4; i++) {
            int low = Math.min(now[i][0], Math.min(now[i][1], now[i][2]));
            int before = Math.min(old[i][0], Math.min(old[i][1], old[i][2]));
            if (low < 150 || low - before < 35) return false;
        }
        return true;
    }

    private void scorePoints(long now) {
        boolean counting = running && !paused;
        // my point: my sound with NO white flash (wait a moment to be sure)
        long mine = soundAt[0];
        if (mine != soundDone[0] && now - mine >= 500) {
            soundDone[0] = mine;
            if (counting && whiteAt < mine - 500) points[0]++;
        }
        // their point: their sound WITH a white flash
        long theirs = soundAt[1];
        if (theirs != soundDone[1]) {
            if (Math.abs(whiteAt - theirs) < 700) {
                soundDone[1] = theirs;
                if (counting) points[1]++;
            } else if (now - theirs > 700) {
                soundDone[1] = theirs;
            }
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            long now = SystemClock.elapsedRealtime();
            count(now);
            try (Image img = reader == null ? null : reader.acquireLatestImage()) {
                if (img != null) latest = corners(img);
            }
            if (latest != null) {
                if (ffa) {
                    if (!history.isEmpty() && white(latest, history.peekFirst())) whiteAt = now;
                } else if (!history.isEmpty() && now - lastFlash > COOLDOWN) {
                    int found = detect(latest, history.peekFirst());
                    if (found >= 0) flashAt[found] = now;
                }
                history.addLast(latest);
                if (history.size() > 8) history.removeFirst();
            }
            // switch only when a flash and the tag sound happen together
            long heardAt = lastSound;
            for (int s = 0; s < 2; s++) {
                if (running && s != state && now - lastFlash > COOLDOWN && now - flashAt[s] < PAIR
                        && Math.abs(flashAt[s] - heardAt) < PAIR) {
                    state = s;
                    lastFlash = now;
                }
            }
            if (ffa) scorePoints(now);
            refresh();
            handler.postDelayed(this, 33);
        }
    };

    @Override
    public void onDestroy() {
        if (overlay != null) closeOverlay();
        releaseCapture();
        super.onDestroy();
    }
}
