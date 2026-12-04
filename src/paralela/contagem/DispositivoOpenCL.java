package paralela.contagem;

import static org.jocl.CL.*;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

import org.jocl.CL;
import org.jocl.CLException;
import org.jocl.Pointer;
import org.jocl.Sizeof;
import org.jocl.cl_device_id;
import org.jocl.cl_platform_id;

/** Um dispositivo OpenCL (GPU, CPU ou acelerador) encontrado na máquina. */
public record DispositivoOpenCL(
        int indice,
        cl_platform_id plataforma,
        cl_device_id id,
        String nomePlataforma,
        String nome,
        String fabricante,
        String tipo,
        String versaoOpenCL,
        String versaoDriver,
        int unidadesComputacao,
        int clockMHz,
        long memoriaGlobalBytes,
        boolean memoriaUnificada) {

    /** Lista todos os dispositivos de todas as plataformas OpenCL (lista vazia se não houver). */
    public static List<DispositivoOpenCL> listar() {
        CL.setExceptionsEnabled(true);
        List<DispositivoOpenCL> lista = new ArrayList<>();
        int[] qtd = new int[1];
        try {
            clGetPlatformIDs(0, null, qtd);
        } catch (CLException e) {
            if (e.getStatus() == CL_PLATFORM_NOT_FOUND_KHR) {
                return lista;
            }
            throw e;
        }
        cl_platform_id[] plataformas = new cl_platform_id[qtd[0]];
        clGetPlatformIDs(plataformas.length, plataformas, null);

        for (cl_platform_id p : plataformas) {
            String nomePlataforma = infoPlataforma(p, CL_PLATFORM_NAME);
            int[] nd = new int[1];
            try {
                clGetDeviceIDs(p, CL_DEVICE_TYPE_ALL, 0, null, nd);
            } catch (CLException e) {
                if (e.getStatus() == CL_DEVICE_NOT_FOUND) {
                    continue;
                }
                throw e;
            }
            cl_device_id[] ids = new cl_device_id[nd[0]];
            clGetDeviceIDs(p, CL_DEVICE_TYPE_ALL, ids.length, ids, null);
            for (cl_device_id d : ids) {
                lista.add(new DispositivoOpenCL(
                        lista.size(), p, d, nomePlataforma,
                        infoTexto(d, CL_DEVICE_NAME),
                        infoTexto(d, CL_DEVICE_VENDOR),
                        tipo(infoLong(d, CL_DEVICE_TYPE)),
                        infoTexto(d, CL_DEVICE_VERSION),
                        infoTexto(d, CL_DRIVER_VERSION),
                        infoInt(d, CL_DEVICE_MAX_COMPUTE_UNITS),
                        infoInt(d, CL_DEVICE_MAX_CLOCK_FREQUENCY),
                        infoLong(d, CL_DEVICE_GLOBAL_MEM_SIZE),
                        consultarMemoriaUnificada(d)));
            }
        }
        return lista;
    }

    /** Todas as GPUs, com as dedicadas (memória própria) primeiro. */
    public static List<DispositivoOpenCL> gpus(List<DispositivoOpenCL> todos) {
        return todos.stream()
                .filter(DispositivoOpenCL::isGpu)
                .sorted(Comparator.comparing((DispositivoOpenCL d) -> d.memoriaUnificada())
                        .thenComparing(Comparator.comparingLong((DispositivoOpenCL d) -> d.memoriaGlobalBytes()).reversed()))
                .toList();
    }

    /** GPU padrão: a dedicada, se houver; senão qualquer GPU; senão qualquer dispositivo. */
    public static Optional<DispositivoOpenCL> padrao(List<DispositivoOpenCL> todos) {
        List<DispositivoOpenCL> g = gpus(todos);
        if (!g.isEmpty()) {
            return Optional.of(g.get(0));
        }
        return todos.stream().findFirst();
    }

    public boolean isGpu() {
        return tipo.equals("GPU");
    }

    /** Nome curto para gráficos e tabelas, ex.: "NVIDIA RTX 4050", "Intel UHD". */
    public String nomeCurto() {
        return nome.replaceAll("\\((?i:r|tm|c)\\)", "")
                .replace("GeForce", "")
                .replace("Laptop GPU", "")
                .replace("Graphics", "")
                .replaceAll("\\s+", " ")
                .strip();
    }

    @Override
    public String toString() {
        return String.format("[%d] %s | %s | %s | %s | %d unidades de computação | %d MHz | %,d MB | memória %s | driver %s",
                indice, nome, tipo, nomePlataforma, versaoOpenCL, unidadesComputacao, clockMHz,
                memoriaGlobalBytes / (1024 * 1024), memoriaUnificada ? "compartilhada (integrada)" : "dedicada",
                versaoDriver);
    }

    // ---- consultas de informação ----

    private static String tipo(long t) {
        if ((t & CL_DEVICE_TYPE_GPU) != 0) {
            return "GPU";
        }
        if ((t & CL_DEVICE_TYPE_CPU) != 0) {
            return "CPU";
        }
        if ((t & CL_DEVICE_TYPE_ACCELERATOR) != 0) {
            return "ACELERADOR";
        }
        return "OUTRO";
    }

    /** CL_DEVICE_HOST_UNIFIED_MEMORY: true em GPUs integradas (memória compartilhada com a CPU). */
    @SuppressWarnings("deprecation")
    private static boolean consultarMemoriaUnificada(cl_device_id d) {
        try {
            return infoInt(d, CL_DEVICE_HOST_UNIFIED_MEMORY) != 0;
        } catch (CLException e) {
            return false;
        }
    }

    private static String infoPlataforma(cl_platform_id p, int param) {
        long[] tam = new long[1];
        clGetPlatformInfo(p, param, 0, null, tam);
        byte[] buf = new byte[(int) tam[0]];
        clGetPlatformInfo(p, param, buf.length, Pointer.to(buf), null);
        return texto(buf);
    }

    static String infoTexto(cl_device_id d, int param) {
        long[] tam = new long[1];
        clGetDeviceInfo(d, param, 0, null, tam);
        byte[] buf = new byte[(int) tam[0]];
        clGetDeviceInfo(d, param, buf.length, Pointer.to(buf), null);
        return texto(buf);
    }

    private static int infoInt(cl_device_id d, int param) {
        int[] v = new int[1];
        clGetDeviceInfo(d, param, Sizeof.cl_uint, Pointer.to(v), null);
        return v[0];
    }

    private static long infoLong(cl_device_id d, int param) {
        long[] v = new long[1];
        clGetDeviceInfo(d, param, Sizeof.cl_ulong, Pointer.to(v), null);
        return v[0];
    }

    private static String texto(byte[] buf) {
        int n = buf.length;
        while (n > 0 && buf[n - 1] == 0) {
            n--;
        }
        return new String(buf, 0, n, StandardCharsets.UTF_8).strip();
    }
}
