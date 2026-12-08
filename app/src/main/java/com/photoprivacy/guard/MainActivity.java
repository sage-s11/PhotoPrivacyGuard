package com.photoprivacy.guard;

import android.content.Intent;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.ImageDecoder;
import android.net.Uri;
import android.os.Build;
import android.os.Bundle;
import android.widget.Button;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.core.content.FileProvider;
import androidx.exifinterface.media.ExifInterface;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.util.ArrayList;

public class MainActivity extends AppCompatActivity {
    private TextView statusText;
    private Button stripButton;
    private Button shareButton;
    private ArrayList<Uri> imageUris = new ArrayList<>();
    private ArrayList<File> cleanedFiles = new ArrayList<>();

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        setContentView(R.layout.activity_main);

        statusText = findViewById(R.id.statusText);
        stripButton = findViewById(R.id.stripButton);
        shareButton = findViewById(R.id.shareButton);

        stripButton.setOnClickListener(v -> stripMetadata());
        shareButton.setOnClickListener(v -> shareCleaned());
        Button appsButton = findViewById(R.id.appsButton);
        appsButton.setOnClickListener(v -> listPhotoAccessApps());

        handleIncomingIntent(getIntent());
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        handleIncomingIntent(intent);
    }

    private void handleIncomingIntent(Intent intent) {
        imageUris.clear();
        cleanedFiles.clear();
        String action = intent.getAction();
        String type = intent.getType();

        if (Intent.ACTION_SEND.equals(action) && type != null && type.startsWith("image/")) {
            Uri uri = intent.getParcelableExtra(Intent.EXTRA_STREAM);
            if (uri != null) imageUris.add(uri);
        } else if (Intent.ACTION_SEND_MULTIPLE.equals(action) && type != null && type.startsWith("image/")) {
            ArrayList<Uri> uris = intent.getParcelableArrayListExtra(Intent.EXTRA_STREAM);
            if (uris != null) imageUris.addAll(uris);
        }

        if (imageUris.isEmpty()) {
            statusText.setText("Share-Time Photo Privacy Guard\n\nShare a photo to this app to check for location data and strip it before sharing further.\n\nAll processing stays on your device.");
            stripButton.setEnabled(false);
            shareButton.setEnabled(false);
        } else {
            checkExif();
        }
    }

    private void checkExif() {
        StringBuilder sb = new StringBuilder();
        sb.append("Received ").append(imageUris.size()).append(" image(s).\n\n");
        boolean hasGps = false;
        for (Uri uri : imageUris) {
            try (InputStream is = getContentResolver().openInputStream(uri)) {
                ExifInterface exif = new ExifInterface(is);
                String lat = exif.getAttribute(ExifInterface.TAG_GPS_LATITUDE);
                String lon = exif.getAttribute(ExifInterface.TAG_GPS_LONGITUDE);
                if (lat != null && lon != null) {
                    hasGps = true;
                    sb.append("• Location data found\n");
                } else {
                    sb.append("• No GPS found\n");
                }
            } catch (Exception e) {
                sb.append("• Could not read EXIF\n");
            }
        }
        statusText.setText(sb.toString());
        stripButton.setEnabled(true);
        shareButton.setEnabled(false);
    }

    private void stripMetadata() {
        cleanedFiles.clear();
        try {
            for (Uri uri : imageUris) {
                Bitmap bitmap;
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                    ImageDecoder.Source source = ImageDecoder.createSource(getContentResolver(), uri);
                    bitmap = ImageDecoder.decodeBitmap(source);
                } else {
                    try (InputStream is = getContentResolver().openInputStream(uri)) {
                        bitmap = BitmapFactory.decodeStream(is);
                    }
                }
                File outFile = new File(getCacheDir(), "cleaned_" + System.currentTimeMillis() + ".jpg");
                try (FileOutputStream fos = new FileOutputStream(outFile)) {
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 90, fos);
                }
                bitmap.recycle();
                cleanedFiles.add(outFile);
            }
            statusText.setText("Metadata stripped from " + cleanedFiles.size() + " image(s).\nLocation and device info removed by re-encoding.\nReady to share.");
            shareButton.setEnabled(true);
            Toast.makeText(this, "Stripped successfully", Toast.LENGTH_SHORT).show();
        } catch (Exception e) {
            statusText.setText("Error stripping: " + e.getMessage());
        }
    }

    private void shareCleaned() {
        if (cleanedFiles.isEmpty()) return;
        Intent shareIntent = new Intent();
        if (cleanedFiles.size() == 1) {
            shareIntent.setAction(Intent.ACTION_SEND);
            Uri uri = FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", cleanedFiles.get(0));
            shareIntent.putExtra(Intent.EXTRA_STREAM, uri);
            shareIntent.setType("image/jpeg");
        } else {
            shareIntent.setAction(Intent.ACTION_SEND_MULTIPLE);
            ArrayList<Uri> uris = new ArrayList<>();
            for (File f : cleanedFiles) {
                uris.add(FileProvider.getUriForFile(this, getPackageName() + ".fileprovider", f));
            }
            shareIntent.putParcelableArrayListExtra(Intent.EXTRA_STREAM, uris);
            shareIntent.setType("image/*");
        }
        shareIntent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        startActivity(Intent.createChooser(shareIntent, "Share cleaned photo(s)"));
    }

    private void listPhotoAccessApps() {
        PackageManager pm = getPackageManager();
        StringBuilder sb = new StringBuilder("Apps that requested photo access:\n\n");
        try {
            for (PackageInfo pi : pm.getInstalledPackages(PackageManager.GET_PERMISSIONS)) {
                if (pi.requestedPermissions != null) {
                    for (String perm : pi.requestedPermissions) {
                        if (perm.contains("READ_MEDIA_IMAGES") || perm.contains("READ_EXTERNAL_STORAGE")) {
                            sb.append("• ").append(pi.applicationInfo.loadLabel(pm)).append("\n");
                            break;
                        }
                    }
                }
            }
        } catch (Exception e) {
            sb.append("Could not list apps: ").append(e.getMessage());
        }
        statusText.setText(sb.toString());
    }
}
