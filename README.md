# Análise comparativa de algoritmos com uso de paralelismo

**Contagem de ocorrências de uma palavra em textos com Java: SerialCPU × ParallelCPU (pool de threads) × ParallelGPU (OpenCL com JOCL 2.0.4)**

Autor: João Lucas Lima Maia · Repositório: <https://github.com/joaolucaslm/paralela>

---

## Sumário

1. [Resumo](#resumo)
2. [Introdução](#1-introdução)
3. [Metodologia](#2-metodologia)
4. [Resultados e Discussão](#3-resultados-e-discussão)
5. [Conclusão](#4-conclusão)
6. [Referências](#5-referências)
7. [Anexos: códigos, execução e formato dos dados](#6-anexos)

---

## Resumo

Este trabalho compara três implementações em Java da contagem de ocorrências de uma palavra em um texto:
**SerialCPU** (um laço simples sobre as palavras), **ParallelCPU** (o texto é dividido em partes contadas por um
pool fixo de threads) e **ParallelGPU** (um kernel OpenCL, chamado via JOCL 2.0.4, testa todas as posições do texto
em paralelo). As três versões usam a mesma definição de palavra e, por isso, produzem exatamente a mesma contagem;
isso foi confirmado por 218 testes automáticos e por contagens de referência calculadas à parte.

As medições usaram cinco entradas de 0,89 MB a 109,8 MB, em dois idiomas (inglês e espanhol), cada uma com uma palavra
frequente e uma rara. Foram 9 configurações de processamento: serial; paralelo em CPU com 1, 2, 4, 6, 8 e 12
threads; GPU dedicada NVIDIA RTX 4050; e GPU integrada Intel UHD. Cada configuração teve 3 execuções de aquecimento e
10 execuções medidas, num total de 900 medições gravadas em CSV e analisadas com média, desvio-padrão, coeficiente
de variação, intervalo de confiança de 95%, speedup, eficiência e métrica de Karp-Flatt.

Principais resultados:

- **Textos pequenos (≤ 2,2 MB):** o ParallelCPU é o mais rápido, com speedup de **3,8× a 5,5×**. A GPU também
  supera o serial (2,7× a 4,3×), mas paga um custo fixo de cerca de 0,5 ms por contagem.
- **Textos grandes (22 MB e 110 MB):** a GPU dedicada vence, com **9,5× e 10,7×**. O ParallelCPU chega a 7,4× e 7,7×,
  e a GPU integrada a 5,6× e 6,3×. Na GPU dedicada, **72% do tempo é cópia do texto pela PCIe**: o kernel sozinho
  seria cerca de 97× mais rápido que o serial.
- **Threads:** a escalabilidade é quase linear até 4 threads (eficiência de 80% a 94%) e cai depois disso, por
  causa da arquitetura híbrida (núcleos P e E) do i5-13420H. Com 12 threads, a eficiência fica entre 32% e 64%.
- **Natureza da entrada:** a frequência da palavra e o idioma não alteram o tempo de forma mensurável. O tempo é
  proporcional ao tamanho em bytes.

---

## 1. Introdução

Contar quantas vezes uma palavra aparece num texto é um problema de **paralelismo de dados**. O texto pode ser
dividido em pedaços independentes, cada pedaço gera uma contagem parcial (etapa *map*) e as parciais são somadas
no final (etapa *reduce*). O único cuidado é não cortar uma palavra na fronteira entre dois pedaços. É um bom caso de
estudo porque o trabalho por byte é pequeno: o desempenho depende muito de como os dados chegam até as unidades de
processamento, e não só de quantas unidades existem.

Os três métodos pedidos foram implementados assim:

| Método | Ideia | Classe |
|---|---|---|
| **SerialCPU** | Um laço percorre o texto palavra por palavra, delimita cada palavra e compara com a palavra buscada. | [`SerialCPU`](src/paralela/contagem/SerialCPU.java) |
| **ParallelCPU** | Um `ExecutorService` com *T* threads; o texto é dividido em *T* partes de tamanho igual, com as fronteiras deslocadas até o próximo separador. Cada parte é contada pelo mesmo laço do serial e as parciais (`Future<Long>`) são somadas. | [`ParallelCPU`](src/paralela/contagem/ParallelCPU.java) |
| **ParallelGPU** | O texto é copiado para a GPU. O kernel OpenCL usa um *work-item* por byte: cada um testa se começa ali uma ocorrência da palavra. As ocorrências são somadas em dois níveis, primeiro na memória local do grupo e depois uma única operação atômica global por grupo. | [`ParallelGPU`](src/paralela/contagem/ParallelGPU.java), [`contar_palavra.cl`](src/paralela/contagem/contar_palavra.cl) |

Os três métodos do enunciado estão expostos em [`ContadorDePalavras`](src/paralela/ContadorDePalavras.java). Cada um
recebe um arquivo `.txt` e uma palavra e devolve a contagem e o tempo. O comando `contar` imprime o resultado no
formato pedido (execução real nesta máquina):

```text
> .\run.ps1 contar amostras\MobyDick.txt whale
Arquivo: amostras\MobyDick.txt (1,28 MB, 222.559 palavras) — palavra: "whale"

SerialCPU: 1244 ocorrências em 3,277 ms
ParallelCPU: 1244 ocorrências em 0,894 ms   (12 threads)
ParallelGPU: 1244 ocorrências em 0,800 ms   (NVIDIA RTX 4050; kernel 0,060 ms; cópia 0,211 ms)
```

A abordagem do trabalho foi:

1. **Uma definição de palavra para todos os métodos**, o que garante resultados idênticos e torna a comparação de
   tempo justa (seção 2.3).
2. **Um framework de teste** ([`Benchmark`](src/paralela/benchmark/Benchmark.java)) que executa toda a matriz
   arquivo × palavra × configuração, com aquecimento, repetições e conferência da contagem em cada execução.
   Os resultados são gravados em CSV.
3. **Análise estatística** dos CSV e **gráficos** gerados em Java (Swing/Java2D), mostrados numa janela com abas e
   exportados em PNG para este relatório.

---

## 2. Metodologia

### 2.1 Ambiente de execução

| Item | Valor |
|---|---|
| CPU | Intel Core i5-13420H: 8 núcleos (4 de desempenho "P" com Hyper-Threading + 4 eficientes "E"), **12 threads lógicas** |
| Memória | 24 GB |
| GPU dedicada | NVIDIA GeForce RTX 4050 Laptop: 20 unidades de computação, 6 GB, OpenCL 3.0 (CUDA), driver 621.40 |
| GPU integrada | Intel UHD Graphics: 48 unidades de computação, memória compartilhada com a CPU, OpenCL 3.0 (NEO), driver 31.0.101.4146 |
| Sistema | Windows 11 Home (10.0.26300), notebook na tomada, plano de energia "Equilibrado" |
| Java | OpenJDK 21.0.12 (Microsoft Build), `-Xmx3g`; código compilado com `--release 17` |
| Biblioteca | JOCL 2.0.4 (o JAR já inclui a DLL nativa para Windows x64) |

A descrição do ambiente é gravada automaticamente em [`resultados/ambiente.txt`](resultados/ambiente.txt), para que o
benchmark possa ser repetido em outras máquinas e comparado.

O trabalho testou **ambientes de processamento variados** numa mesma máquina: CPU com um núcleo, CPU multinúcleo
com 1 a 12 threads, GPU dedicada (memória própria, acessada pela PCIe) e GPU integrada (compartilha a RAM com a CPU).

### 2.2 Conjuntos de dados

Os três livros da amostra (Projeto Gutenberg) têm tamanhos e idiomas diferentes. Para observar o comportamento com
volumes maiores, o programa gera dois arquivos sintéticos concatenando os três livros 5 e 25 vezes
([`GeradorDeDados`](src/paralela/benchmark/GeradorDeDados.java)). Como o conteúdo é repetido, a contagem esperada é
exatamente 5× ou 25× a soma das contagens nos livros, o que também serviu de verificação.

| Arquivo | Idioma | Tamanho (MB) | Palavras | Palavras buscadas (ocorrências) |
|---|---|---:|---:|---|
| Dracula (eBook #345) | inglês | 0,89 | 166.773 | "the" (8.104), "dracula" (40) |
| MobyDick (eBook #2701) | inglês | 1,28 | 222.559 | "the" (14.727), "whale" (1.244) |
| DonQuixote (eBook #2000) | espanhol | 2,23 | 386.784 | "que" (20.769), "sancho" (2.174) |
| Livros-x5 (sintético) | misto | 21,96 | 3.880.580 | "the" (115.095), "whale" (6.225) |
| Livros-x25 (sintético) | misto | 109,81 | 19.402.900 | "the" (575.475), "whale" (31.125) |

Em cada arquivo foi buscada uma palavra **frequente** e uma **rara**, para verificar se a quantidade de ocorrências
(e de escritas no contador) influencia o tempo.

### 2.3 Definição de palavra

Uma busca ingênua por substring contaria "the" dentro de "there" ou "other". Ela também daria resultados diferentes
entre CPU e GPU, caso cada versão tratasse pontuação e maiúsculas do seu jeito. Para evitar isso, o texto passa por
uma **normalização única** ([`Texto.normalizar`](src/paralela/texto/Texto.java)):

- cada caractere que é letra ou dígito (`Character.isLetterOrDigit`) vira minúscula;
- qualquer outro caractere (espaço, pontuação, aspas curvas, travessão, apóstrofo, quebra de linha) vira o byte `' '`;
- o resultado é codificado em UTF-8 num `byte[]`. As letras acentuadas do espanhol (á, ñ) continuam dentro da palavra
  como bytes ≥ 0x80.

Uma palavra é, então, uma sequência máxima de bytes diferentes de `' '`. A palavra buscada passa pela mesma
normalização, e a busca não diferencia maiúsculas de minúsculas ("Whale", "WHALE" e "whale’s" contam como "whale").
A leitura e a normalização são iguais para os três métodos e ficam **fora** do tempo medido, com tempo registrado à
parte (de 21 ms no Dracula a 838 ms no Livros-x25).

### 2.4 O que é medido em cada método

| Método | Incluído no tempo de uma contagem | Fora do tempo (feito uma vez) |
|---|---|---|
| SerialCPU | o laço sobre todo o texto | — |
| ParallelCPU | divisão em partes, submissão das tarefas, contagem nas threads, espera e soma das parciais | criação do pool de threads |
| ParallelGPU | alocação dos 3 buffers, **cópia do texto para a GPU**, execução do kernel, leitura do resultado e liberação dos buffers | criação do contexto e da fila e compilação do kernel (*setup*: 50 ms na NVIDIA, 216 ms na Intel UHD) |

Na GPU, o tempo do kernel e o da cópia também são medidos separadamente com o *profiling* de eventos do OpenCL
(`CL_QUEUE_PROFILING_ENABLE`), o que permite decompor o tempo total (seção 3.5).

### 2.5 Framework de teste e protocolo de medição

- **Matriz de testes:** 5 arquivos × 2 palavras × 9 configurações (SerialCPU; ParallelCPU com 1, 2, 4, 6, 8 e 12
  threads; ParallelGPU na NVIDIA e na Intel UHD) = 90 configurações.
- **Repetições:** para cada configuração, **3 execuções de aquecimento** descartadas (compilação JIT da JVM,
  inicialização preguiçosa do driver) e **10 execuções medidas** (o enunciado pede pelo menos 3). Total: 900 medições.
- **Cronômetro:** `System.nanoTime()` (monotônico, resolução de nanossegundos).
- **Conferência:** em toda execução medida, a contagem é comparada com a do SerialCPU; se divergir, o benchmark aborta.
- **Corretude:** o comando `verificar` executa 218 testes ([`Verificacao`](src/paralela/Verificacao.java)): casos de
  borda (palavra no início e no fim, texto vazio, pontuação, acentos, apóstrofos curvos, CRLF), 200 textos
  aleatórios com contagem ingênua de referência e as amostras reais com valores calculados à parte em Python.
  Todos os testes rodam em todos os métodos, com 1 a 13 threads e nas duas GPUs.
- **Registro:** [`resultados/execucoes.csv`](resultados/execucoes.csv) guarda uma linha por execução medida (dados
  brutos) e [`resultados/resumo.csv`](resultados/resumo.csv) guarda as estatísticas por configuração (formato na
  seção 6.4).

### 2.6 Análise estatística

Para cada configuração (amostra de *n* = 10 tempos):

- **Média** $\bar{x}$, **desvio-padrão amostral** $s$ (divisor $n-1$), **mediana**, mínimo e máximo;
- **Coeficiente de variação** $CV = s/\bar{x}$, que mede a estabilidade da medição;
- **Intervalo de confiança de 95%** da média: $\bar{x} \pm t_{0{,}975;\,n-1}\, s/\sqrt{n}$, com
  $t_{0{,}975;\,9} = 2{,}262$ (t de Student);
- **Speedup** $S = \bar{T}_{\text{serial}} / \bar{T}_{\text{método}}$ e **eficiência** $E = S/p$ (com *p* threads);
- **Fração serial experimental de Karp-Flatt** $e = \dfrac{1/S - 1/p}{1 - 1/p}$, que estima a parte não
  paralelizável (overheads incluídos) e se relaciona com a **Lei de Amdahl** $S(p) = 1/\big(f + (1-f)/p\big)$;
- **Vazão** (GB/s) = bytes processados ÷ tempo.

---

## 3. Resultados e Discussão

Os gráficos abaixo foram gerados pelo próprio programa (`graficos --exportar`) a partir de
[`resultados/resumo.csv`](resultados/resumo.csv). A janela Swing (`graficos`) mostra os mesmos gráficos com
dicas ao passar o mouse e uma aba com a tabela completa. Salvo indicação, os valores se referem à palavra frequente
de cada arquivo.

### 3.1 Corretude

Os três métodos produziram **a mesma contagem em todas as 900 execuções medidas**, e os 218 testes de verificação
passaram. As contagens também batem com a referência independente (por exemplo, `dracula` = 40, `whale` = 1.244,
`sancho` = 2.174) e com a multiplicação exata nos arquivos sintéticos ("the": 23.019 × 25 = 575.475).

### 3.2 Tempo × tamanho da entrada

![Tempo de contagem × tamanho do arquivo](docs/graficos/1_tempo_por_tamanho.png)

| Arquivo | SerialCPU | ParallelCPU (12 threads) | GPU NVIDIA RTX 4050 | GPU Intel UHD |
|---|---:|---:|---:|---:|
| Dracula (0,9 MB) | 2,24 ± 0,07 ms | **0,59 ± 0,07 ms** | 0,73 ± 0,08 ms | 0,84 ± 0,05 ms |
| MobyDick (1,3 MB) | 3,11 ± 0,06 ms | **0,58 ± 0,03 ms** | 0,73 ± 0,02 ms | 0,87 ± 0,07 ms |
| DonQuixote (2,2 MB) | 5,33 ± 0,24 ms | **0,97 ± 0,10 ms** | 1,32 ± 0,31 ms | 1,42 ± 0,08 ms |
| Livros-x5 (22,0 MB) | 54,37 ± 1,29 ms | 7,31 ± 0,81 ms | **5,74 ± 0,14 ms** | 9,68 ± 0,31 ms |
| Livros-x25 (109,8 MB) | 272,2 ± 2,4 ms | 35,42 ± 6,33 ms | **25,53 ± 0,65 ms** | 43,34 ± 1,77 ms |

<sub>Média ± desvio-padrão de 10 execuções. Em negrito, o mais rápido em cada linha.</sub>

- O **SerialCPU** cresce de forma linear com o tamanho: a vazão fica constante em cerca de **0,40 GB/s** em todos os
  arquivos (é uma reta de inclinação 1 no gráfico log-log).
- As versões paralelas têm duas fases. Nos arquivos pequenos o tempo quase não muda entre 0,9 MB e 1,3 MB
  (NVIDIA: 0,73 ms nos dois), porque domina um **custo fixo**: acordar as threads e esperar os `Future` na CPU, ou
  as chamadas ao driver na GPU. Nos arquivos grandes o custo fixo é diluído e o tempo passa a crescer linearmente.
- **Ponto de virada:** a GPU dedicada passa à frente do ParallelCPU entre 2,2 MB e 22 MB. Por interpolação no
  gráfico log-log, isso acontece por volta de **8 MB**. A GPU integrada nunca alcança o ParallelCPU de 12 threads.

### 3.3 Speedup por arquivo

![Speedup em relação ao SerialCPU por arquivo](docs/graficos/2_speedup_por_arquivo.png)

| Arquivo | ParallelCPU (12 threads) | GPU NVIDIA RTX 4050 | GPU Intel UHD |
|---|---:|---:|---:|
| Dracula | **3,83×** | 3,06× | 2,66× |
| MobyDick | **5,34×** | 4,25× | 3,59× |
| DonQuixote | **5,48×** | 4,03× | 3,75× |
| Livros-x5 | 7,44× | **9,48×** | 5,62× |
| Livros-x25 | 7,69× | **10,66×** | 6,28× |

Todas as versões paralelas superam o serial **em todos os arquivos**, e o ganho cresce com o tamanho da entrada.
O ParallelCPU vence nos livros individuais e a GPU dedicada vence nos arquivos grandes. Esse speedup da GPU **não
inclui o setup** (contexto e compilação do kernel), que é pago uma vez por execução do programa. Se uma única
contagem tivesse de pagar o setup:

- no Dracula, a NVIDIA levaria 0,73 + 50 ≈ **51 ms**, cerca de 23× **mais lento** que o serial (2,24 ms);
- no Livros-x25, a NVIDIA levaria 25,5 + 50 ≈ 76 ms, ainda 3,6× mais rápida que o serial, mas **mais lenta que o
  ParallelCPU** (35,4 ms). A Intel UHD levaria 43,3 + 216 ≈ 260 ms, praticamente o mesmo que o serial.

O setup da NVIDIA se paga, em relação ao ParallelCPU, depois de cerca de **5 contagens** no arquivo de 110 MB
(50,1 ms ÷ 9,9 ms economizados por contagem). Isso explica o exemplo do enunciado, em que a GPU aparece com milhares
de milissegundos: uma medição que inclui a inicialização do OpenCL é dominada por ela.

### 3.4 Comportamento com diferentes números de núcleos (ParallelCPU)

![Speedup do ParallelCPU × número de threads](docs/graficos/3_speedup_por_threads.png)

| Threads | Dracula | MobyDick | DonQuixote | Livros-x5 | Livros-x25 |
|---:|---:|---:|---:|---:|---:|
| 1 | 0,97× (97%) | 0,98× (98%) | 0,96× (96%) | 0,99× (99%) | 1,00× (100%) |
| 2 | 1,66× (83%) | 1,90× (95%) | 1,89× (95%) | 1,96× (98%) | 1,98× (99%) |
| 4 | 3,21× (80%) | 3,62× (90%) | 3,37× (84%) | 3,61× (90%) | 3,75× (94%) |
| 6 | 3,43× (57%) | 2,81× (47%) | 3,97× (66%) | 4,62× (77%) | 4,63× (77%) |
| 8 | 3,68× (46%) | 3,59× (45%) | 5,09× (64%) | 5,80× (72%) | 6,02× (75%) |
| 12 | 3,83× (32%) | 5,34× (45%) | 5,48× (46%) | 7,44× (62%) | 7,69× (64%) |

<sub>Speedup em relação ao SerialCPU (eficiência = speedup ÷ threads entre parênteses).</sub>

- **Com 1 thread** o ParallelCPU fica 0% a 4% mais lento que o serial. Esse é o custo puro da infraestrutura
  (submeter a tarefa ao pool e esperar o `Future`).
- **Até 4 threads** o ganho é quase linear (eficiência de 80% a 99%). O sistema provavelmente coloca cada thread num
  núcleo P diferente.
- **Acima de 4 threads** a eficiência cai: 47% a 77% com 6 threads e 32% a 64% com 12. O i5-13420H tem só 4
  núcleos P (8 threads com Hyper-Threading) e 4 núcleos E, mais lentos. Como o texto é dividido em **partes de
  tamanho igual** (particionamento estático), a parte que cai num núcleo E, ou que divide um núcleo P com outra
  thread, termina por último e define o tempo total. Esse **desbalanceamento de carga** é o principal limitador. A
  memória não é o gargalo: com 12 threads a vazão é de 3,1 GB/s, muito abaixo da banda da RAM.
- **A fração serial de Karp-Flatt com 12 threads cai com o tamanho da entrada:** 0,19 no Dracula, 0,11 no MobyDick e
  no DonQuixote, 0,06 no Livros-x5 e **0,05** no Livros-x25. Os custos fixos (criar tarefas, sincronizar) pesam menos
  quando há mais trabalho, como prevê a Lei de Gustafson. Se essa fração fosse a única limitação, a Lei de Amdahl
  daria um teto de ~20× (1/0,05) mesmo com infinitas threads. Como *e* foi medido com 12 threads, ele também inclui o
  desbalanceamento entre núcleos P e E descrito acima.
- Os desvios pontuais (como o MobyDick com 6 threads: 2,81×, menor que com 4) ocorrem em execuções de ~1 ms, nas quais
  o escalonamento do sistema operacional pesa muito (seção 3.7).

### 3.5 GPU: onde o tempo de uma contagem é gasto

![ParallelGPU: composição do tempo](docs/graficos/4_composicao_gpu.png)

| GPU | Arquivo | Total | Kernel | Cópia | Demais custos | Setup (uma vez) |
|---|---|---:|---:|---:|---:|---:|
| NVIDIA RTX 4050 | Dracula | 0,734 ms | 0,047 ms (6%) | 0,145 ms (20%) | 0,541 ms | 50 ms |
| NVIDIA RTX 4050 | DonQuixote | 1,32 ms | 0,067 ms (5%) | 0,369 ms (28%) | 0,887 ms | 50 ms |
| NVIDIA RTX 4050 | Livros-x25 | 25,53 ms | 2,81 ms (11%) | **18,40 ms (72%)** | 4,32 ms | 50 ms |
| Intel UHD | Dracula | 0,842 ms | 0,269 ms (32%) | 0,057 ms (7%) | 0,517 ms | 216 ms |
| Intel UHD | DonQuixote | 1,42 ms | 0,687 ms (48%) | 0,131 ms (9%) | 0,605 ms | 216 ms |
| Intel UHD | Livros-x25 | 43,34 ms | **30,83 ms (71%)** | 6,87 ms (16%) | 5,64 ms | 216 ms |

<sub>"Demais custos" = total − kernel − cópia: alocação e liberação dos buffers, chamadas ao driver e leitura do resultado.</sub>

As duas GPUs têm **gargalos opostos**:

- **GPU dedicada (NVIDIA):** o kernel processa os 110 MB em 2,8 ms (~**39 GB/s**). Sozinho, ele seria **~97× mais
  rápido** que o serial. Mas o texto precisa atravessar a PCIe até a memória da placa: a cópia leva 18,4 ms
  (~6 GB/s) e consome 72% do tempo. A banda fica abaixo do pico do barramento porque o `byte[]` Java está em memória
  paginável, o que obriga o driver a passar por um buffer intermediário fixado (*pinned*).
- **GPU integrada (Intel UHD):** a "cópia" é barata (~16 GB/s), porque é uma cópia dentro da própria RAM. Em
  compensação, o kernel é ~11× mais lento que na NVIDIA (3,6 GB/s), já que há menos poder de computação e a banda de
  memória é dividida com a CPU. Aqui 71% do tempo é o kernel.
- **Arquivos pequenos:** em ambas as GPUs, cerca de 0,4 a 0,9 ms por contagem são custos fixos (as "demais custos"
  passam de 60% no Dracula). Isso explica por que a GPU perde para o ParallelCPU abaixo de ~8 MB.

Em resumo, a GPU compensa quando há **muito dado por transferência**, ou quando o dado já está na GPU e pode ser
reaproveitado (por exemplo, para buscar várias palavras no mesmo texto copiado uma vez só).

### 3.6 Natureza da entrada: palavra frequente × rara, inglês × espanhol

![Palavra frequente × palavra rara](docs/graficos/5_palavra_frequente_rara.png)

| Configuração | Livros-x25 "the" (575.475 ocorr.) | Livros-x25 "whale" (31.125 ocorr.) | Razão frequente ÷ rara |
|---|---:|---:|---:|
| SerialCPU | 272,2 ms | 265,9 ms | 1,02 |
| ParallelCPU (8 threads) | 45,18 ms | 45,07 ms | 1,00 |
| ParallelCPU (12 threads) | 35,42 ms | 46,17 ms | 0,77 |
| GPU NVIDIA RTX 4050 | 25,53 ms | 25,60 ms | 1,00 |
| GPU Intel UHD | 43,34 ms | 43,69 ms | 0,99 |

- **Frequência da palavra:** no SerialCPU e na NVIDIA, a razão entre os tempos com a palavra frequente e com a rara
  ficou entre **0,95 e 1,04 em todos os arquivos**. Uma palavra 18 vezes mais frequente não custa mais. No serial, o
  custo é percorrer todos os bytes (a comparação só acontece quando o tamanho da palavra coincide). Na GPU, a redução
  em dois níveis faz no máximo uma operação atômica global por grupo de 256 work-items, então não há disputa no
  contador.
- A única diferença grande (ParallelCPU com 12 threads: 35,4 × 46,2 ms) **não é efeito da palavra**. Com 8 threads,
  as duas palavras dão o mesmo tempo (45,18 × 45,07 ms, CV < 2%), enquanto com 12 threads o CV sobe para 10% a 18%.
  Com todos os processadores lógicos ocupados, qualquer atividade do sistema atrasa uma das partes.
- **Idioma:** o Dom Quixote, em espanhol, com acentos (bytes multibyte em UTF-8) e mais palavras curtas, tem a mesma
  vazão serial dos livros em inglês: 0,42 GB/s, contra 0,40 GB/s no Dracula e 0,41 GB/s no Moby Dick. O que
  determina o tempo é o **tamanho em bytes**, não o idioma nem o vocabulário.

### 3.7 Variabilidade das medições e limitações

| Método | CV mediano | CV máximo (configuração) |
|---|---:|---|
| SerialCPU | 2,4% | 8,8% (Dracula, "dracula") |
| ParallelCPU | 5,9% | 25,0% (MobyDick, "the", 8 threads) |
| ParallelGPU | 8,7% | 36,9% (Dracula, "dracula", NVIDIA) |

- O serial é o mais estável. As versões paralelas variam mais, sobretudo em execuções abaixo de 1 ms, nas quais
  dezenas de microssegundos de escalonamento ou de latência do driver representam uma fração grande do total. Nos
  arquivos grandes os intervalos de confiança são estreitos (ex.: NVIDIA no Livros-x25: 25,53 ms, IC95% de 25,06 a
  26,00 ms), exceto no ParallelCPU com 12 threads.
- **Limitações:** uma única máquina (notebook, sujeito a turbo e temperatura); as configurações rodam em ordem fixa,
  não intercalada, então variações lentas do sistema afetam configurações diferentes de modo diferente; o tempo de
  leitura e normalização do arquivo não entra na comparação (é igual para todos os métodos).

---

## 4. Conclusão

As três versões foram implementadas, produzem resultados idênticos e foram comparadas com um protocolo reprodutível
(aquecimento, 10 repetições, conferência da contagem, CSV e estatística). Os resultados mostram que **a melhor
escolha depende do volume de dados**:

- **Textos pequenos (até alguns MB):** o **ParallelCPU** é a melhor opção, com speedup de 3,8× a 5,5×. Os custos
  fixos da GPU (~0,5 ms por contagem e 50 a 216 ms de setup) não compensam.
- **Textos grandes (dezenas de MB ou mais):** a **GPU dedicada** é a mais rápida (10,7× em 110 MB), mas o gargalo é a
  cópia pela PCIe, não o cálculo. O kernel seria ~97× mais rápido que o serial se o texto já estivesse na GPU.
- A **GPU integrada** fica sempre atrás da CPU multinúcleo neste problema: transferir é barato, mas o kernel é lento.
- A **escalabilidade na CPU** é quase linear até o número de núcleos P (4) e cai depois disso, pela arquitetura
  híbrida e pelo particionamento estático. A fração serial (Karp-Flatt, com 12 threads) cai de 0,19 para 0,05
  conforme a entrada cresce.
- A **frequência da palavra e o idioma** não afetam o desempenho de forma mensurável; o **tamanho em bytes** é o fator
  dominante.

**Trabalhos futuros:**

- dividir o texto em mais partes do que threads (ou usar `ForkJoinPool` com *work stealing*), para equilibrar a carga
  entre núcleos P e E;
- na GPU, usar memória fixada ou mapeada (`CL_MEM_ALLOC_HOST_PTR`) e sobrepor cópia e kernel em blocos (*pipelining*);
- reaproveitar o texto já copiado para buscar várias palavras numa única transferência;
- repetir o estudo em outras máquinas, com execuções intercaladas em ordem aleatória.

---

## 5. Referências

1. KHRONOS GROUP. *The OpenCL Specification, Version 3.0*. Disponível em: <https://registry.khronos.org/OpenCL/>.
2. HUTTER, M. *JOCL: Java bindings for OpenCL*, versão 2.0.4. Disponível em: <http://www.jocl.org/>.
3. ORACLE. *Java SE 21 API: `java.util.concurrent.ExecutorService`*. Disponível em: <https://docs.oracle.com/en/java/javase/21/docs/api/java.base/java/util/concurrent/ExecutorService.html>.
4. GOETZ, B. et al. *Java Concurrency in Practice*. Addison-Wesley, 2006.
5. AMDAHL, G. M. Validity of the single processor approach to achieving large scale computing capabilities. *AFIPS Conference Proceedings*, v. 30, p. 483–485, 1967.
6. GUSTAFSON, J. L. Reevaluating Amdahl's law. *Communications of the ACM*, v. 31, n. 5, p. 532–533, 1988.
7. KARP, A. H.; FLATT, H. P. Measuring parallel processor performance. *Communications of the ACM*, v. 33, n. 5, p. 539–543, 1990.
8. JAIN, R. *The Art of Computer Systems Performance Analysis*. Wiley, 1991.
9. PROJECT GUTENBERG. *Dracula* (#345), *Moby Dick; Or, The Whale* (#2701), *Don Quijote* (#2000). Disponível em: <https://www.gutenberg.org/>.
10. INTEL. *Intel Core i5-13420H Processor: especificações*. Disponível em: <https://ark.intel.com/>.

---

## 6. Anexos

### 6.1 Como compilar e executar

Requisitos: **JDK 17 ou superior** e um driver OpenCL (o da placa de vídeo). Não é preciso Maven nem Gradle: o JOCL
está em [`lib/jocl-2.0.4.jar`](lib/jocl-2.0.4.jar) e os scripts localizam o JDK (`JAVA_HOME`, `PATH` ou `~/.jdks`).

```powershell
# Windows (PowerShell). Se a política de execução bloquear scripts, use:
#   powershell -ExecutionPolicy Bypass -File .\run.ps1 <comando>
.\build.ps1                                       # compila e gera out\paralela.jar
.\run.ps1 dispositivos                            # lista os dispositivos OpenCL
.\run.ps1 verificar                               # 218 testes de corretude (3 métodos, 1-13 threads, todas as GPUs)
.\run.ps1 contar amostras\MobyDick.txt whale      # os 3 métodos num arquivo
.\run.ps1 contar amostras\Dracula.txt the --threads 4 --dispositivo 1
.\run.ps1 benchmark                               # gera resultados\execucoes.csv, resumo.csv e ambiente.txt
.\run.ps1 benchmark --execucoes 5 --threads 1,2,4,8 --sem-gerados   # variações
.\run.ps1 graficos                                # janela Swing com os gráficos e a tabela
.\run.ps1 graficos --exportar                     # grava os PNG em docs\graficos
```

```bash
# Linux / macOS / Git Bash
./build.sh && ./run.sh verificar && ./run.sh benchmark && ./run.sh graficos --exportar
```

O benchmark completo leva menos de 1 minuto nesta máquina (cerca de 35 s de medições, mais a geração dos arquivos
sintéticos na primeira vez). Os arquivos sintéticos (`amostras/geradas/`, 132 MB) são gerados automaticamente e
ficam fora do Git.

### 6.2 Estrutura do projeto

```text
amostras/                       Dracula.txt, MobyDick.txt, DonQuixote.txt (+ geradas/, ignorada pelo Git)
lib/jocl-2.0.4.jar              biblioteca JOCL (com as DLLs/SOs nativas)
src/paralela/
  Main.java                     linha de comando: contar | benchmark | graficos | dispositivos | verificar | gerar-dados
  ContadorDePalavras.java       os 3 métodos do enunciado: serialCPU, parallelCPU, parallelGPU (arquivo + palavra)
  Verificacao.java              testes de corretude
  texto/Texto.java              leitura e normalização (definição de palavra)
  contagem/SerialCPU.java       versão serial
  contagem/ParallelCPU.java     versão paralela com pool de threads
  contagem/ParallelGPU.java     versão OpenCL (JOCL)
  contagem/contar_palavra.cl    kernel OpenCL
  contagem/DispositivoOpenCL.java  descoberta de plataformas e dispositivos
  benchmark/                    Benchmark, Estatisticas, Csv, GeradorDeDados, Ambiente
  graficos/                     GraficosApp (Swing), gráficos em Java2D, ExportadorPNG
resultados/                     execucoes.csv, resumo.csv, ambiente.txt (desta máquina)
docs/graficos/                  PNGs usados neste relatório
build.ps1, run.ps1, build.sh, run.sh
```

### 6.3 Códigos das implementações

**SerialCPU**: laço sobre as palavras ([arquivo completo](src/paralela/contagem/SerialCPU.java)). O mesmo laço
conta cada parte no ParallelCPU.

```java
static long contarIntervalo(byte[] t, int inicio, int fim, byte[] palavra) {
    final int m = palavra.length;
    long ocorrencias = 0;
    int i = inicio;
    while (i < fim) {
        // pula separadores
        while (i < fim && t[i] == Texto.SEPARADOR) {
            i++;
        }
        if (i >= fim) {
            break;
        }
        // delimita a palavra [s, i)
        int s = i;
        while (i < fim && t[i] != Texto.SEPARADOR) {
            i++;
        }
        if (i - s == m && Arrays.equals(t, s, i, palavra, 0, m)) {
            ocorrencias++;
        }
    }
    return ocorrencias;
}
```

**ParallelCPU**: pool fixo, divisão em partes sem cortar palavras e soma das parciais
([arquivo completo](src/paralela/contagem/ParallelCPU.java)).

```java
public Resultado contar(byte[] texto, byte[] palavra) {
    long t0 = System.nanoTime();
    final int n = texto.length;
    final int partes = threads;
    List<Future<Long>> parciais = new ArrayList<>(partes);

    int inicio = 0;
    for (int k = 1; k <= partes; k++) {
        int fim = (k == partes) ? n : proximoSeparador(texto, (int) ((long) n * k / partes));
        fim = Math.max(fim, inicio);
        final int a = inicio;
        final int b = fim;
        parciais.add(pool.submit(() -> SerialCPU.contarIntervalo(texto, a, b, palavra)));
        inicio = fim;
    }

    long total = 0;
    try {
        for (Future<Long> f : parciais) {
            total += f.get();
        }
    } catch (InterruptedException e) {
        Thread.currentThread().interrupt();
        throw new IllegalStateException("Contagem interrompida", e);
    } catch (ExecutionException e) {
        throw new IllegalStateException("Falha numa thread de contagem", e.getCause());
    }
    return Resultado.cpu(total, System.nanoTime() - t0);
}
```

**ParallelGPU**: uma contagem completa: buffers, cópia, kernel e leitura
([arquivo completo](src/paralela/contagem/ParallelGPU.java), com o setup no construtor).

```java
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
```

**Kernel OpenCL** ([`contar_palavra.cl`](src/paralela/contagem/contar_palavra.cl)):

```c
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
```

**Normalização** (definição de palavra, [arquivo completo](src/paralela/texto/Texto.java)): letra/dígito em
minúsculas e todo o resto como `' '`, codificados em UTF-8.

```java
int cp = s.codePointAt(i);
i += Character.charCount(cp);
if (!Character.isLetterOrDigit(cp)) {
    saida[n++] = SEPARADOR;
    continue;
}
cp = Character.toLowerCase(cp);
// ... codificação UTF-8 de cp em 1 a 4 bytes
```

Os demais códigos (framework de benchmark, estatística, CSV e gráficos Swing) estão em [`src/paralela`](src/paralela).

### 6.4 Formato dos arquivos CSV

CSV padrão (RFC 4180): separador vírgula, decimal com ponto, UTF-8. Tempos em milissegundos.

**`resultados/execucoes.csv`** (uma linha por execução medida):
`data_hora, arquivo, tamanho_bytes, total_palavras, palavra, metodo, threads, dispositivo, execucao, ocorrencias,
tempo_ms, tempo_kernel_ms, tempo_transferencia_ms, tempo_setup_ms` (as três últimas só na GPU).

**`resultados/resumo.csv`** (uma linha por configuração):
`arquivo, tamanho_bytes, tamanho_mb, total_palavras, palavra, ocorrencias, metodo, threads, dispositivo, rotulo, n,
media_ms, desvio_ms, mediana_ms, min_ms, max_ms, cv_pct, ic95_inf_ms, ic95_sup_ms, speedup, eficiencia,
media_kernel_ms, media_transferencia_ms, setup_ms`.

---

**Link do projeto no GitHub:** <https://github.com/joaolucaslm/paralela>
