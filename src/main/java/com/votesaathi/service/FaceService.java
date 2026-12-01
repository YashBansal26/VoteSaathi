package com.votesaathi.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import java.util.Locale;
import java.util.StringJoiner;

/**
 * Face match at sign-in. The browser turns a face into 128 numbers (a "descriptor", using the open-source face-api.js
 * model that runs on the voter's own device), so no live camera image ever leaves the device. At registration the
 * descriptor of the registered photo is stored; at sign-in the browser sends a descriptor of the live camera picture and
 * the server compares the two. The stored descriptor is never sent back, so a page script cannot fake a match by copying it.
 */
@Service
public class FaceService {
    public static final int SIZE = 128;
    /** Distance below which two descriptors are the same person. face-api.js suggests 0.6; 0.5 is stricter. */
    private final double threshold;
    private final boolean required;

    public FaceService(@Value("${votesaathi.face.threshold:0.5}") double threshold,
                       @Value("${votesaathi.face.required:false}") boolean required) {
        this.threshold = threshold; this.required = required;
    }

    /** True when voters with a registered photo must pass the face check (no "skip"). */
    public boolean required() { return required; }
    public double threshold() { return threshold; }

    /** Checks and tidies a descriptor from the browser. Returns it as comma-separated text. */
    public String clean(double[] d) {
        if (d == null || d.length != SIZE) throw new ApiException(HttpStatus.BAD_REQUEST, "The face data is not valid. Try the camera again.");
        StringJoiner j = new StringJoiner(",");
        double norm = 0;
        for (double x : d) {
            if (!Double.isFinite(x) || Math.abs(x) > 2) throw new ApiException(HttpStatus.BAD_REQUEST, "The face data is not valid. Try the camera again.");
            norm += x * x;
            j.add(String.format(Locale.ROOT, "%.5f", x));
        }
        if (norm < 0.01) throw new ApiException(HttpStatus.BAD_REQUEST, "The face data is not valid. Try the camera again.");
        return j.toString();
    }

    static double[] parse(String s) {
        String[] p = s.split(",");
        double[] d = new double[p.length];
        for (int i = 0; i < p.length; i++) d[i] = Double.parseDouble(p[i]);
        return d;
    }

    public double distance(String stored, double[] live) {
        double[] a = parse(stored);
        if (a.length != live.length) return Double.MAX_VALUE;
        double s = 0;
        for (int i = 0; i < a.length; i++) s += (a[i] - live[i]) * (a[i] - live[i]);
        return Math.sqrt(s);
    }

    /** A registered photo must be a small JPEG or PNG data URL. */
    public static String cleanPhoto(String photo) {
        if (photo == null || photo.isBlank()) return null;
        if (photo.length() > 250_000 || !photo.matches("data:image/(jpeg|png);base64,[A-Za-z0-9+/=]+"))
            throw new ApiException(HttpStatus.BAD_REQUEST, "The photo must be a JPEG or PNG under 180 KB.");
        return photo;
    }
}
