package ua.nure.neurorobot.ai;

import java.io.ByteArrayOutputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.List;

/** Checks shapes, ranges and finiteness of parameters and hashes them. Stateless and thread-safe. */
public class DenseModelValidator implements ModelValidator {

    /** Creates the validator. */
    public DenseModelValidator() {
    }

    @Override
    public void validateDimensions(ModelArchitecture architecture, ModelParameters parameters) {
        List<LayerSpec> layers = architecture.layers();
        if (layers.size() < 2) {
            throw new IllegalArgumentException("a network needs at least two layers");
        }
        LayerSpec first = layers.get(0);
        LayerSpec last = layers.get(layers.size() - 1);
        if (first.kind() != LayerKind.INPUT || first.units() != architecture.observationKeys().size()) {
            throw new IllegalArgumentException("first layer must be INPUT with one unit per observation key");
        }
        if (last.kind() != LayerKind.OUTPUT || last.units() != architecture.actionKeys().size()) {
            throw new IllegalArgumentException("last layer must be OUTPUT with one unit per action key");
        }
        for (int i = 0; i < layers.size(); i++) {
            if (layers.get(i).units() < 1) {
                throw new IllegalArgumentException("layer " + i + " has no units");
            }
            if (i > 0 && i < layers.size() - 1 && layers.get(i).kind() != LayerKind.DENSE) {
                throw new IllegalArgumentException("layer " + i + " must be DENSE");
            }
        }
        if (parameters.schemaVersion() != architecture.schemaVersion()) {
            throw new IllegalArgumentException("schema version of parameters differs from the architecture");
        }
        NetworkParams.of(architecture, parameters);
    }

    @Override
    public void validateRanges(ModelParameters parameters, double limit) {
        for (int k = 0; k < parameters.weights().size(); k++) {
            double[] v = parameters.weights().get(k).values();
            for (int i = 0; i < v.length; i++) {
                if (!(v[i] >= -limit && v[i] <= limit)) {
                    throw new IllegalArgumentException("weights[" + k + "][" + i + "] outside [-" + limit + ", " + limit + "]");
                }
            }
        }
        for (int k = 0; k < parameters.biases().size(); k++) {
            double[] v = parameters.biases().get(k);
            for (int i = 0; i < v.length; i++) {
                if (!(v[i] >= -limit && v[i] <= limit)) {
                    throw new IllegalArgumentException("biases[" + k + "][" + i + "] outside [-" + limit + ", " + limit + "]");
                }
            }
        }
    }

    @Override
    public void validateFinite(ModelParameters parameters) {
        for (int k = 0; k < parameters.weights().size(); k++) {
            double[] v = parameters.weights().get(k).values();
            for (int i = 0; i < v.length; i++) {
                if (!Double.isFinite(v[i])) {
                    throw new IllegalArgumentException("weights[" + k + "][" + i + "] is not finite");
                }
            }
        }
        for (int k = 0; k < parameters.biases().size(); k++) {
            double[] v = parameters.biases().get(k);
            for (int i = 0; i < v.length; i++) {
                if (!Double.isFinite(v[i])) {
                    throw new IllegalArgumentException("biases[" + k + "][" + i + "] is not finite");
                }
            }
        }
    }

    @Override
    public String computeHash(ModelParameters parameters) {
        try {
            ByteArrayOutputStream bytes = new ByteArrayOutputStream();
            DataOutputStream out = new DataOutputStream(bytes);
            out.writeInt(parameters.schemaVersion());
            out.writeInt(parameters.weights().size());
            for (ParameterTensor t : parameters.weights()) {
                out.writeInt(t.rows());
                out.writeInt(t.cols());
                out.writeInt(t.values().length);
                writeValues(out, t.values());
            }
            out.writeInt(parameters.biases().size());
            for (double[] bias : parameters.biases()) {
                out.writeInt(bias.length);
                writeValues(out, bias);
            }
            out.flush();
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes.toByteArray());
            return java.util.HexFormat.of().formatHex(digest);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void writeValues(DataOutputStream out, double[] values) throws IOException {
        for (double v : values) {
            out.writeLong(v == 0.0 ? 0L : Double.doubleToLongBits(v));
        }
    }
}
