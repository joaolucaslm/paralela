/*
 * Contagem de uma palavra num texto normalizado (minúsculas; todo caractere que não é
 * letra/dígito virou o byte ' ').
 *
 * Um work-item por posição i do texto: a posição é uma ocorrência se
 *   - começa uma palavra   (i == 0 ou texto[i-1] == ' '),
 *   - termina uma palavra  (i + m == n ou texto[i+m] == ' '),
 *   - e os m bytes a partir de i são iguais à palavra buscada.
 *
 * Redução em dois níveis para evitar contenção na memória global:
 *   1) cada work-item que achou uma ocorrência incrementa um contador local do grupo;
 *   2) um único work-item por grupo soma o contador do grupo no total global.
 */
__kernel void contarPalavra(__global const uchar *texto,
                            const int n,
                            __global const uchar *palavra,
                            const int m,
                            __global int *total)
{
    __local int contagemGrupo;

    const int i = (int) get_global_id(0);
    const int lid = (int) get_local_id(0);

    if (lid == 0) {
        contagemGrupo = 0;
    }
    barrier(CLK_LOCAL_MEM_FENCE);

    /* o global size é arredondado para múltiplo do local size: ignora i >= n */
    if (i + m <= n
            && (i == 0 || texto[i - 1] == ' ')
            && (i + m == n || texto[i + m] == ' ')) {
        int k = 0;
        while (k < m && texto[i + k] == palavra[k]) {
            k++;
        }
        if (k == m) {
            atomic_inc(&contagemGrupo);
        }
    }
    barrier(CLK_LOCAL_MEM_FENCE);

    if (lid == 0 && contagemGrupo > 0) {
        atomic_add(total, contagemGrupo);
    }
}
