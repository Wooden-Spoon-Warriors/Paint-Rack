package uk.woodenspoon.paintrack;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.Intent;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Matrix;
import android.net.Uri;
import android.os.Bundle;
import android.provider.MediaStore;
import android.util.AtomicFile;
import android.util.Base64;
import android.view.View;
import android.webkit.JavascriptInterface;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.FrameLayout;
import android.widget.Toast;

import androidx.core.content.FileProvider;
import androidx.core.view.ViewCompat;
import androidx.core.view.WindowInsetsCompat;
import androidx.exifinterface.media.ExifInterface;

import com.google.mlkit.vision.common.InputImage;
import com.google.mlkit.vision.text.Text;
import com.google.mlkit.vision.text.TextRecognition;
import com.google.mlkit.vision.text.TextRecognizer;
import com.google.mlkit.vision.text.latin.TextRecognizerOptions;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;

public class MainActivity extends Activity {
    private static final int CAMERA = 1, GALLERY = 2, SAVE_CSV = 3;
    private WebView web;
    private boolean pageReady;
    private String pendingScript;
    private String pendingCsv;

    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        if (state != null) pendingCsv = state.getString("csv");
        web = new WebView(this);
        web.getSettings().setJavaScriptEnabled(true);
        web.addJavascriptInterface(new Bridge(), "Android");
        web.setWebViewClient(new WebViewClient() {
            @Override
            public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) {
                return true; // only the bundled page is ever shown
            }
        });
        FrameLayout root = new FrameLayout(this);
        root.addView(web);
        ViewCompat.setOnApplyWindowInsetsListener(root, (View v, WindowInsetsCompat insets) -> {
            androidx.core.graphics.Insets i = insets.getInsets(
                    WindowInsetsCompat.Type.systemBars() | WindowInsetsCompat.Type.ime());
            v.setPadding(i.left, i.top, i.right, i.bottom);
            return WindowInsetsCompat.CONSUMED;
        });
        setContentView(root);
        web.loadUrl("file:///android_asset/index.html");
    }

    @Override
    protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out);
        out.putString("csv", pendingCsv);
    }

    @Override
    public void onBackPressed() {
        web.evaluateJavascript("window.goBack && goBack()", handled -> {
            if (!"true".equals(handled)) finish();
        });
    }

    /** Runs a script now, or once the page has loaded if Android restarted the app. */
    private void toPage(String script) {
        runOnUiThread(() -> {
            if (pageReady) web.evaluateJavascript(script, null);
            else pendingScript = script;
        });
    }

    private File photoFile() {
        File dir = new File(getCacheDir(), "photos");
        dir.mkdirs();
        return new File(dir, "capture.jpg");
    }

    private Uri photoUri() {
        return FileProvider.getUriForFile(this, getPackageName() + ".files", photoFile());
    }

    private AtomicFile dataFile() {
        return new AtomicFile(new File(getFilesDir(), "paintrack.json"));
    }

    private void toast(String message) {
        runOnUiThread(() -> Toast.makeText(this, message, Toast.LENGTH_LONG).show());
    }

    private void launch(Intent intent, int code) {
        try {
            startActivityForResult(intent, code);
        } catch (ActivityNotFoundException e) {
            toast("No app on this phone can do that.");
        }
    }

    @Override
    protected void onActivityResult(int code, int result, Intent data) {
        if (result != RESULT_OK) return;
        if (code == CAMERA) {
            read(Uri.fromFile(photoFile()));
        } else if (code == GALLERY && data != null && data.getData() != null) {
            read(data.getData());
        } else if (code == SAVE_CSV && data != null && data.getData() != null && pendingCsv != null) {
            try (OutputStream out = getContentResolver().openOutputStream(data.getData(), "wt")) {
                out.write(pendingCsv.getBytes(StandardCharsets.UTF_8));
                toast("Saved.");
            } catch (Exception e) {
                toast("The file could not be saved.");
            }
        }
    }

    /** On-device text recognition. The model is inside the APK. */
    private void read(Uri uri) {
        toPage("onReading()");
        try {
            InputImage image = InputImage.fromFilePath(this, uri);
            String thumb = thumbnail(uri);
            TextRecognizer recognizer = TextRecognition.getClient(TextRecognizerOptions.DEFAULT_OPTIONS);
            recognizer.process(image)
                    .addOnSuccessListener(text -> {
                        JSONArray lines = new JSONArray();
                        for (Text.TextBlock block : text.getTextBlocks()) {
                            for (Text.Line line : block.getLines()) lines.put(line.getText());
                        }
                        toPage("onText(" + lines + "," + JSONObject.quote(thumb) + ")");
                    })
                    .addOnFailureListener(e -> toPage("onReadFailed()"))
                    .addOnCompleteListener(t -> recognizer.close());
        } catch (Exception e) {
            toPage("onReadFailed()");
        }
    }

    /** A small upright JPEG for the paint list, as a data URL. Empty if it cannot be made. */
    private String thumbnail(Uri uri) {
        try {
            BitmapFactory.Options options = new BitmapFactory.Options();
            options.inJustDecodeBounds = true;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                BitmapFactory.decodeStream(in, null, options);
            }
            options.inSampleSize = 1;
            while (Math.max(options.outWidth, options.outHeight) / options.inSampleSize > 640) options.inSampleSize *= 2;
            options.inJustDecodeBounds = false;
            Bitmap bitmap;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                bitmap = BitmapFactory.decodeStream(in, null, options);
            }
            int degrees;
            try (InputStream in = getContentResolver().openInputStream(uri)) {
                degrees = new ExifInterface(in).getRotationDegrees();
            }
            float scale = 200f / Math.max(bitmap.getWidth(), bitmap.getHeight());
            Matrix matrix = new Matrix();
            matrix.postScale(scale, scale);
            matrix.postRotate(degrees);
            Bitmap small = Bitmap.createBitmap(bitmap, 0, 0, bitmap.getWidth(), bitmap.getHeight(), matrix, true);
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            small.compress(Bitmap.CompressFormat.JPEG, 80, out);
            return "data:image/jpeg;base64," + Base64.encodeToString(out.toByteArray(), Base64.NO_WRAP);
        } catch (Exception e) {
            return "";
        }
    }

    /** Called from the bundled page. */
    private class Bridge {
        @JavascriptInterface
        public void ready() {
            runOnUiThread(() -> {
                pageReady = true;
                if (pendingScript != null) web.evaluateJavascript(pendingScript, null);
                pendingScript = null;
            });
        }

        /** Returns "" for a new install and null if saved data exists but cannot be read. */
        @JavascriptInterface
        public String load() {
            AtomicFile file = dataFile();
            try {
                return new String(file.readFully(), StandardCharsets.UTF_8);
            } catch (java.io.FileNotFoundException e) {
                return file.getBaseFile().exists() ? null : "";
            } catch (Exception e) {
                return null;
            }
        }

        @JavascriptInterface
        public boolean save(String json) {
            AtomicFile file = dataFile();
            FileOutputStream out = null;
            try {
                out = file.startWrite();
                out.write(json.getBytes(StandardCharsets.UTF_8));
                file.finishWrite(out);
                return true;
            } catch (Exception e) {
                if (out != null) file.failWrite(out);
                return false;
            }
        }

        @JavascriptInterface
        public void takePhoto() {
            runOnUiThread(() -> {
                photoFile().delete();
                Uri uri = photoUri();
                Intent intent = new Intent(MediaStore.ACTION_IMAGE_CAPTURE).putExtra(MediaStore.EXTRA_OUTPUT, uri);
                intent.setClipData(ClipData.newRawUri("photo", uri));
                intent.addFlags(Intent.FLAG_GRANT_WRITE_URI_PERMISSION | Intent.FLAG_GRANT_READ_URI_PERMISSION);
                launch(intent, CAMERA);
            });
        }

        @JavascriptInterface
        public void pickPhoto() {
            runOnUiThread(() -> launch(new Intent(Intent.ACTION_GET_CONTENT)
                    .setType("image/*").addCategory(Intent.CATEGORY_OPENABLE), GALLERY));
        }

        @JavascriptInterface
        public void share(String text) {
            runOnUiThread(() -> startActivity(Intent.createChooser(
                    new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT, text), "Share list")));
        }

        @JavascriptInterface
        public void saveCsv(String name, String csv) {
            runOnUiThread(() -> {
                pendingCsv = csv;
                launch(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                        .setType("text/csv").putExtra(Intent.EXTRA_TITLE, name), SAVE_CSV);
            });
        }
    }
}
