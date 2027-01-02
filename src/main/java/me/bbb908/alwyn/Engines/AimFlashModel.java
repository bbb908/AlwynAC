package me.bbb908.alwyn.Engines;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;

/**
 * Local inference for the mcaimcloud "flash" aim model.
 */
public final class AimFlashModel {

    public static final String FORMAT = "mcaimcloud-aim-detector";
    public static final int VERSION = 1;
    public static final String DEFAULT_RESOURCE = "/aim-flash.json";

    private final int windowSize;
    private final int featureCount;
    private final double clip;
    private final double[] mean;
    private final double[] std;
    private final Layer[] layers;

    private AimFlashModel(int windowSize, int featureCount, double clip,
                          double[] mean, double[] std, Layer[] layers) {
        this.windowSize = windowSize;
        this.featureCount = featureCount;
        this.clip = clip;
        this.mean = mean;
        this.std = std;
        this.layers = layers;
    }

    public int windowSize() {
        return windowSize;
    }

    public int featureCount() {
        return featureCount;
    }

    public int parameterCount() {
        int total = 0;
        for (Layer layer : layers) {
            total += layer.weights.length + layer.biases.length;
        }
        return total;
    }

    public static AimFlashModel loadBundled() {
        return loadBundled(DEFAULT_RESOURCE);
    }

    public static AimFlashModel loadBundled(String resourcePath) {
        InputStream stream = AimFlashModel.class.getResourceAsStream(resourcePath);
        if (stream == null) {
            throw new IllegalStateException("Missing model resource " + resourcePath);
        }
        try (Reader reader = new InputStreamReader(stream, StandardCharsets.UTF_8)) {
            return fromJson(reader);
        } catch (Exception e) {
            throw new IllegalStateException("Could not read model resource " + resourcePath + ": " + e.getMessage(), e);
        }
    }

    public static AimFlashModel fromJson(String json) {
        return fromJson(new java.io.StringReader(json));
    }

    public static AimFlashModel fromJson(Reader reader) {
        JsonObject root = JsonParser.parseReader(reader).getAsJsonObject();

        String format = requiredString(root, "format");
        if (!FORMAT.equals(format)) {
            throw new IllegalArgumentException("Unsupported model format: " + format);
        }
        int version = requiredInt(root, "version");
        if (version != VERSION) {
            throw new IllegalArgumentException("Unsupported model version: " + version);
        }
        int windowSize = requiredInt(root, "windowSize");
        if (windowSize < 2) {
            throw new IllegalArgumentException("Unsupported model window size: " + windowSize);
        }
        int featureCount = requiredInt(root, "featureCount");
        if (featureCount != AimFlashFeatures.FEATURE_COUNT) {
            throw new IllegalArgumentException("Model expects " + featureCount
                    + " features, code extracts " + AimFlashFeatures.FEATURE_COUNT);
        }

        JsonObject normalization = requiredObject(root, "normalization");
        double clip = optionalDouble(normalization, "clip", 8.0);
        if (!Double.isFinite(clip) || clip <= 0) clip = 8.0;
        double[] mean = doubleArray(normalization, "mean", featureCount, "normalization.mean");
        double[] std = doubleArray(normalization, "std", featureCount, "normalization.std");

        JsonArray layerArray = requiredArray(root, "layers");
        if (layerArray.size() == 0) {
            throw new IllegalArgumentException("Model has no layers");
        }
        Layer[] layers = new Layer[layerArray.size()];
        int previousOut = featureCount;
        for (int i = 0; i < layers.length; i++) {
            JsonObject layerObj = layerArray.get(i).getAsJsonObject();
            int nIn = requiredInt(layerObj, "nIn");
            int nOut = requiredInt(layerObj, "nOut");
            if (nIn != previousOut) {
                throw new IllegalArgumentException("Layer " + i + " expects " + nIn
                        + " inputs, previous layer outputs " + previousOut);
            }
            double[] weights = doubleArray(layerObj, "W", nIn * nOut, "layers[" + i + "].W");
            double[] biases = doubleArray(layerObj, "b", nOut, "layers[" + i + "].b");
            layers[i] = new Layer(nIn, nOut, weights, biases);
            previousOut = nOut;
        }
        if (previousOut != 1) {
            throw new IllegalArgumentException("Model output layer must have 1 output, got " + previousOut);
        }

        return new AimFlashModel(windowSize, featureCount, clip, mean, std, layers);
    }

    public double[] normalize(double[] rawFeatures) {
        if (rawFeatures == null || rawFeatures.length != featureCount) {
            throw new IllegalArgumentException("Expected " + featureCount + " raw features, got "
                    + (rawFeatures == null ? 0 : rawFeatures.length));
        }
        double[] normalized = new double[featureCount];
        for (int i = 0; i < featureCount; i++) {
            double sd = std[i];
            if (!(sd != 0.0) || !Double.isFinite(sd)) sd = 1.0;
            double value = (rawFeatures[i] - mean[i]) / sd;
            if (!Double.isFinite(value)) value = 0.0;
            if (value > clip) value = clip;
            if (value < -clip) value = -clip;
            normalized[i] = value;
        }
        return normalized;
    }

    public double predictProbability(double[] rawFeatures) {
        return predictProbabilityNormalized(normalize(rawFeatures));
    }

    public double predictProbabilityNormalized(double[] normalized) {
        double[] activations = normalized;
        for (int li = 0; li < layers.length; li++) {
            Layer layer = layers[li];
            boolean isOutput = li == layers.length - 1;
            if (activations.length != layer.nIn) {
                throw new IllegalArgumentException("Layer " + li + " expected " + layer.nIn
                        + " activations, got " + activations.length);
            }
            double[] out = new double[layer.nOut];
            for (int o = 0; o < layer.nOut; o++) {
                double sum = layer.biases[o];
                int offset = o * layer.nIn;
                for (int i = 0; i < layer.nIn; i++) {
                    sum += layer.weights[offset + i] * activations[i];
                }
                out[o] = isOutput ? sum : (sum > 0.0 ? sum : 0.0);
            }
            activations = out;
        }
        return sigmoid(activations[0]);
    }

    private static double sigmoid(double x) {
        if (x >= 0.0) {
            double z = Math.exp(-x);
            return 1.0 / (1.0 + z);
        }
        double z = Math.exp(x);
        return z / (1.0 + z);
    }

    private static String requiredString(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            throw new IllegalArgumentException("Model is missing " + key);
        }
        return element.getAsString();
    }

    private static int requiredInt(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive()) {
            throw new IllegalArgumentException("Model is missing " + key);
        }
        double value = element.getAsDouble();
        if (!Double.isFinite(value) || value != Math.rint(value)) {
            throw new IllegalArgumentException("Model field " + key + " is not an integer");
        }
        return (int) value;
    }

    private static double optionalDouble(JsonObject object, String key, double fallback) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonPrimitive()) return fallback;
        try {
            return element.getAsDouble();
        } catch (RuntimeException e) {
            return fallback;
        }
    }

    private static JsonObject requiredObject(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonObject()) {
            throw new IllegalArgumentException("Model is missing " + key);
        }
        return element.getAsJsonObject();
    }

    private static JsonArray requiredArray(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException("Model is missing " + key);
        }
        return element.getAsJsonArray();
    }

    private static double[] doubleArray(JsonObject object, String key, int expectedLength, String label) {
        JsonElement element = object.get(key);
        if (element == null || !element.isJsonArray()) {
            throw new IllegalArgumentException("Model is missing " + label);
        }
        JsonArray array = element.getAsJsonArray();
        if (array.size() != expectedLength) {
            throw new IllegalArgumentException(label + " has " + array.size()
                    + " values, expected " + expectedLength);
        }
        double[] values = new double[expectedLength];
        for (int i = 0; i < expectedLength; i++) {
            values[i] = array.get(i).getAsDouble();
        }
        return values;
    }

    private static final class Layer {
        final int nIn;
        final int nOut;
        final double[] weights;
        final double[] biases;

        Layer(int nIn, int nOut, double[] weights, double[] biases) {
            this.nIn = nIn;
            this.nOut = nOut;
            this.weights = weights;
            this.biases = biases;
        }
    }
}
