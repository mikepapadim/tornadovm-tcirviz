import uk.ac.manchester.tornado.api.tile.FillMode;
import uk.ac.manchester.tornado.api.tile.PartitionView;
import uk.ac.manchester.tornado.api.tile.TileContext;
import uk.ac.manchester.tornado.api.tile.TileResults;
import uk.ac.manchester.tornado.api.types.arrays.FloatArray;
import uk.ac.manchester.tornado.api.types.arrays.IntArray;

/**
 * MathDx Tile (TornadoVM 8.3.1): cuSolverDx, cuBLASDx and cuFFTDx routines called on tiles, inside a
 * TileContext kernel. TC checks their shapes and emits the library calls; CUDA only. Turning the CUDA
 * code into PTX needs CUDA 13.5 and NVIDIA's MathDx Tile package.
 */
public class TileMathDx {

    private static final int N = 32;
    private static final int RHS = 4;

    /** Solves A X = B for a symmetric positive-definite A; info is 0 on success. */
    public static void choleskySolve(TileContext tc, FloatArray a, FloatArray b, IntArray info) {
        PartitionView aView = tc.partition(tc.view(a, N, N), N, N);
        PartitionView bView = tc.partition(tc.view(b, N, RHS), N, RHS);
        PartitionView infoView = tc.partition(tc.view(info, 1), 1);
        TileResults solved = tc.solver().choleskySolve(aView.load(0, 0), bView.load(0, 0), FillMode.LOWER);
        bView.store(solved.get(0), 0, 0);
        infoView.store(tc.reshape(solved.get(1), 1), 0);
    }

    /** 64-point complex FFTs of 1024 rows, 16 rows a block; the last axis holds (real, imaginary). */
    public static void fftRows(TileContext tc, FloatArray signal) {
        PartitionView rows = tc.partition(tc.view(signal, 1024, 64, 2), 16, 64, 2);
        rows.store(tc.fft().fft(rows.load(tc.bidX(), 0, 0), 1), tc.bidX(), 0, 0);
    }
}
