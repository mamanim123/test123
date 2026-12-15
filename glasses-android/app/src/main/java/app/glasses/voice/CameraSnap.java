package app.glasses.voice;

import android.Manifest;
import android.content.Context;
import android.graphics.ImageFormat;
import android.hardware.camera2.CameraCaptureSession;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraDevice;
import android.hardware.camera2.CameraManager;
import android.hardware.camera2.CaptureRequest;
import android.media.Image;
import android.media.ImageReader;
import android.os.Handler;
import android.os.HandlerThread;
import android.util.Base64;
import android.util.Log;
import android.util.Size;
import java.nio.ByteBuffer;
import java.util.Collections;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

final class CameraSnap {
    private static final String TAG = "LiveTools";

    static String take(Context ctx) {
        if (ctx == null || ctx.checkSelfPermission(Manifest.permission.CAMERA) != 0) return "";
        CameraManager mgr = ctx.getSystemService(CameraManager.class);
        if (mgr == null) return "";
        HandlerThread thread = new HandlerThread("camera-snap");
        thread.start();
        Handler handler = new Handler(thread.getLooper());
        CompletableFuture<String> out = new CompletableFuture<>();
        final CameraDevice[] devRef = new CameraDevice[1];
        final ImageReader[] readerRef = new ImageReader[1];
        try {
            String camId = pickCamera(mgr);
            if (camId == null) return "";
            Size sz = pickSize(mgr.getCameraCharacteristics(camId));
            ImageReader reader = ImageReader.newInstance(sz.getWidth(), sz.getHeight(), ImageFormat.JPEG, 2);
            readerRef[0] = reader;
            reader.setOnImageAvailableListener(r -> {
                try (Image img = r.acquireLatestImage()) {
                    if (img == null) return;
                    ByteBuffer buf = img.getPlanes()[0].getBuffer();
                    byte[] bytes = new byte[buf.remaining()];
                    buf.get(bytes);
                    out.complete(Base64.encodeToString(bytes, Base64.NO_WRAP));
                } catch (Exception e) {
                    Log.w(TAG, "bg snap read error", e);
                    out.complete("");
                }
            }, handler);
            mgr.openCamera(camId, new CameraDevice.StateCallback() {
                @Override public void onOpened(CameraDevice camera) {
                    devRef[0] = camera;
                    try {
                        camera.createCaptureSession(Collections.singletonList(reader.getSurface()),
                            new CameraCaptureSession.StateCallback() {
                                @Override public void onConfigured(CameraCaptureSession session) {
                                    try {
                                        CaptureRequest.Builder req = camera.createCaptureRequest(CameraDevice.TEMPLATE_STILL_CAPTURE);
                                        req.addTarget(reader.getSurface());
                                        req.set(CaptureRequest.CONTROL_AF_MODE, CaptureRequest.CONTROL_AF_MODE_CONTINUOUS_PICTURE);
                                        req.set(CaptureRequest.CONTROL_AE_MODE, CaptureRequest.CONTROL_AE_MODE_ON);
                                        req.set(CaptureRequest.JPEG_QUALITY, (byte) 80);
                                        session.capture(req.build(), null, handler);
                                    } catch (Exception e) {
                                        Log.w(TAG, "bg snap capture error", e);
                                        out.complete("");
                                    }
                                }
                                @Override public void onConfigureFailed(CameraCaptureSession session) {
                                    Log.w(TAG, "bg snap configure failed");
                                    out.complete("");
                                }
                            }, handler);
                    } catch (Exception e) {
                        Log.w(TAG, "bg snap session error", e);
                        out.complete("");
                    }
                }
                @Override public void onDisconnected(CameraDevice camera) { out.complete(""); }
                @Override public void onError(CameraDevice camera, int error) {
                    Log.w(TAG, "bg snap camera error " + error);
                    out.complete("");
                }
            }, handler);
            String jpeg = out.get(8, TimeUnit.SECONDS);
            return jpeg != null && jpeg.length() < 3000000 ? jpeg : "";
        } catch (Exception e) {
            Log.w(TAG, "bg snap failed", e);
            return "";
        } finally {
            try { if (devRef[0] != null) devRef[0].close(); } catch (Exception ignored) {}
            try { if (readerRef[0] != null) readerRef[0].close(); } catch (Exception ignored) {}
            thread.quitSafely();
        }
    }

    private static String pickCamera(CameraManager mgr) throws Exception {
        String fallback = null;
        for (String id : mgr.getCameraIdList()) {
            if (fallback == null) fallback = id;
            Integer facing = mgr.getCameraCharacteristics(id).get(CameraCharacteristics.LENS_FACING);
            if (facing != null && facing == CameraCharacteristics.LENS_FACING_BACK) return id;
        }
        return fallback;
    }

    private static Size pickSize(CameraCharacteristics cc) {
        var map = cc.get(CameraCharacteristics.SCALER_STREAM_CONFIGURATION_MAP);
        if (map == null) return new Size(1280, 720);
        Size[] sizes = map.getOutputSizes(ImageFormat.JPEG);
        if (sizes == null || sizes.length == 0) return new Size(1280, 720);
        Size best = sizes[0];
        for (Size s : sizes) {
            if (s.getWidth() <= 1280 && s.getHeight() <= 1280) {
                if (best.getWidth() > 1280 || best.getHeight() > 1280 || s.getWidth() * s.getHeight() > best.getWidth() * best.getHeight()) {
                    best = s;
                }
            }
        }
        return best;
    }
}
