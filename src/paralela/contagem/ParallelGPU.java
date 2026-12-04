package paralela.contagem;

import static org.jocl.CL.*;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import org.jocl.CL;
import org.jocl.CLException;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_command_queue;
import org.jocl.cl_context;
import org.jocl.cl_context_properties;
import org.jocl.cl_device_id;
import org.jocl.cl_event;
import org.jocl.cl_kernel;
import org.jocl.cl_mem;
import org.jocl.cl_program;
import org.jocl.cl_queue_properties;

/**
 * Versão paralela na GPU com OpenCL (JOCL): o texto é copiado para a memória do dispositivo e
 * o kernel {@code contar_palavra.cl} testa todas as posições do texto em paralelo
 * (um work-item por byte).
 *
 * <p>O setup (contexto, fila, compilação do kernel) é feito uma vez no construtor e tem o
 * tempo registrado em {@link #tempoSetupMs()}. Cada chamada a {@link #contar} mede o caminho
 * completo: alocação dos buffers, cópia do texto para a GPU, execução do kernel, leitura do
 * resultado e liberação dos buffers. O tempo só do kernel e o da cópia vêm do profiling de
 * eventos do OpenCL.</p>
 */
public final class ParallelGPU implements AutoCloseable {

    public static final int LOCAL_SIZE_PADRAO = 256;

    private final DispositivoOpenCL dispositivo;
    private final cl_context contexto;
    private final cl_command_queue fila;
    private final cl_program programa;
    private final cl_kernel kernel;
    private final int localSize;
    private final double tempoSetupMs;

    public ParallelGPU(DispositivoOpenCL dispositivo) {
        this(dispositivo, LOCAL_SIZE_PADRAO);
    }

    public ParallelGPU(DispositivoOpenCL dispositivo, int localSizePreferido) {
        long t0 = System.nanoTime();
        CL.setExceptionsEnabled(true);
        this.dispositivo = dispositivo;
        cl_device_id id = dispositivo.id();

        cl_context_properties props = new cl_context_properties();
        props.addProperty(CL_CONTEXT_PLATFORM, dispositivo.plataforma());
        this.contexto = clCreateContext(props, 1, new cl_device_id[] {id}, null, null, null);
        this.fila = criarFila(contexto, dispositivo);

        this.programa = clCreateProgramWithSource(contexto, 1, new String[] {fonteKernel()}, null, null);
        try {
            clBuildProgram(programa, 1, new cl_device_id[] {id}, null, null, null);
        } catch (CLException e) {
            throw new IllegalStateException("Falha ao compilar o kernel OpenCL:\n" + logCompilacao(programa, id), e);
        }
        this.kernel = clCreateKernel(programa, "contarPalavra", null);

        long[] maxGrupo = new long[1];
        clGetKernelWorkGroupInfo(kernel, id, CL_KERNEL_WORK_GROUP_SIZE, Sizeof.size_t, Pointer.to(maxGrupo), null);
        this.localSize = (int) Math.max(1, Math.min(localSizePreferido, maxGrupo[0]));

        this.tempoSetupMs = (System.nanoTime() - t0) / 1e6;
    }

    public Resultado contar(byte[] texto, byte[] palavra) {
        long t0 = System.nanoTime();
        final int n = texto.length;
        final int m = palavra.length;
        if (n < m) {
            return new Resultado(0, (System.nanoTime() - t0) / 1e6, 0, 0);
        }

        cl_mem memTexto = null;
        cl_mem memPalavra = null;
        cl_mem memTotal = null;
        cl_event evCopia = null;
        cl_event evKernel = null;
        try {
            memTexto = clCreateBuffer(contexto, CL_MEM_READ_ONLY, n, null, null);
            memPalavra = clCreateBuffer(contexto, CL_MEM_READ_ONLY | CL_MEM_COPY_HOST_PTR, m, Pointer.to(palavra), null);
            memTotal = clCreateBuffer(contexto, CL_MEM_READ_WRITE | CL_MEM_COPY_HOST_PTR, Sizeof.cl_int,
                    Pointer.to(new int[] {0}), null);

            // cópia host -> GPU
            evCopia = new cl_event();
            clEnqueueWriteBuffer(fila, memTexto, CL_TRUE, 0, n, Pointer.to(texto), 0, null, evCopia);

            clSetKernelArg(kernel, 0, Sizeof.cl_mem, Pointer.to(memTexto));
            clSetKernelArg(kernel, 1, Sizeof.cl_int, Pointer.to(new int[] {n}));
            clSetKernelArg(kernel, 2, Sizeof.cl_mem, Pointer.to(memPalavra));
            clSetKernelArg(kernel, 3, Sizeof.cl_int, Pointer.to(new int[] {m}));
            clSetKernelArg(kernel, 4, Sizeof.cl_mem, Pointer.to(memTotal));

            long global = ((long) n + localSize - 1) / localSize * localSize;
            evKernel = new cl_event();
            clEnqueueNDRangeKernel(fila, kernel, 1, null, new long[] {global}, new long[] {localSize},
                    0, null, evKernel);

            // GPU -> host (bloqueante: a fila é em ordem, então o kernel já terminou)
            int[] total = new int[1];
            clEnqueueReadBuffer(fila, memTotal, CL_TRUE, 0, Sizeof.cl_int, Pointer.to(total), 0, null, null);

            double kernelMs = duracaoMs(evKernel);
            double copiaMs = duracaoMs(evCopia);
            liberar(memTexto, memPalavra, memTotal);
            memTexto = memPalavra = memTotal = null;
            return new Resultado(total[0], (System.nanoTime() - t0) / 1e6, kernelMs, copiaMs);
        } finally {
            liberar(memTexto, memPalavra, memTotal);
            if (evCopia != null) {
                clReleaseEvent(evCopia);
            }
            if (evKernel != null) {
                clReleaseEvent(evKernel);
            }
        }
    }

    public DispositivoOpenCL dispositivo() {
        return dispositivo;
    }

    public int localSize() {
        return localSize;
    }

    /** Tempo de criação do contexto, da fila e de compilação do kernel (feito uma vez). */
    public double tempoSetupMs() {
        return tempoSetupMs;
    }

    @Override
    public void close() {
        clReleaseKernel(kernel);
        clReleaseProgram(programa);
        clReleaseCommandQueue(fila);
        clReleaseContext(contexto);
    }

    // ---- auxiliares ----

    @SuppressWarnings("deprecation")
    private static cl_command_queue criarFila(cl_context contexto, DispositivoOpenCL d) {
        if (d.versaoOpenCL().startsWith("OpenCL 1.")) {
            return clCreateCommandQueue(contexto, d.id(), CL_QUEUE_PROFILING_ENABLE, null);
        }
        cl_queue_properties qp = new cl_queue_properties();
        qp.addProperty(CL_QUEUE_PROPERTIES, CL_QUEUE_PROFILING_ENABLE);
        return clCreateCommandQueueWithProperties(contexto, d.id(), qp, null);
    }

    private static double duracaoMs(cl_event ev) {
        long[] inicio = new long[1];
        long[] fim = new long[1];
        clGetEventProfilingInfo(ev, CL_PROFILING_COMMAND_START, Sizeof.cl_ulong, Pointer.to(inicio), null);
        clGetEventProfilingInfo(ev, CL_PROFILING_COMMAND_END, Sizeof.cl_ulong, Pointer.to(fim), null);
        return (fim[0] - inicio[0]) / 1e6;
    }

    private static void liberar(cl_mem... mems) {
        for (cl_mem mem : mems) {
            if (mem != null) {
                clReleaseMemObject(mem);
            }
        }
    }

    private static String fonteKernel() {
        try (InputStream in = ParallelGPU.class.getResourceAsStream("contar_palavra.cl")) {
            if (in == null) {
                throw new IllegalStateException("Recurso contar_palavra.cl não encontrado no classpath");
            }
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    private static String logCompilacao(cl_program programa, cl_device_id id) {
        long[] tam = new long[1];
        clGetProgramBuildInfo(programa, id, CL_PROGRAM_BUILD_LOG, 0, null, tam);
        byte[] buf = new byte[(int) tam[0]];
        clGetProgramBuildInfo(programa, id, CL_PROGRAM_BUILD_LOG, buf.length, Pointer.to(buf), null);
        return new String(buf, StandardCharsets.UTF_8).strip();
    }
}
