# Calculadora e Visualizador 3D de Peças CAD

Aplicativo Android desenvolvido para a disciplina de Cálculo III da Fundação Universidade Federal de Rondônia (UNIR). A partir de um arquivo STL, a calculadora exibe a peça em 3D e determina seu volume, sua massa, seu centro de massa e seu tensor de inércia. O modo de realidade aumentada permite posicionar o modelo sobre uma superfície do ambiente usando a câmera.

## Funcionalidades

| Modo | O que é possível fazer |
| --- | --- |
| **Calculadora 3D** | Importar STL binário ou ASCII pelo seletor de arquivos do Android, acompanhar o carregamento, girar a peça e aproximar ou afastar a visualização com dois dedos. |
| **Propriedades físicas** | Escolher densidade constante ou linear em X, Y ou Z. Acompanhar o recálculo da massa, do centro de massa e do tensor de inércia ao alterar a densidade. |
| **Visualização dos resultados** | Exibir o marcador do centro de massa e, no modo de densidade linear, um mapa de cores com legenda. Consultar a matriz do tensor de inércia e uma explicação dos seus termos. |
| **Realidade aumentada** | Importar um STL, posicioná-lo no ambiente, confirmar a posição, reposicionar ou remover o modelo. Após confirmar, girar por arraste, redimensionar com dois dedos e exibir o centro de massa para densidade uniforme. |

## Como usar

### Calculadora 3D

1. Na tela inicial, escolha **Calculadora 3D** e toque em **Importar objeto 3D**.
2. Selecione um arquivo `.stl` e informe a unidade usada nas coordenadas do modelo (milímetros, centímetros ou metros).
3. Em **Densidade do Material**, escolha **Constante** para aplicar um valor à peça inteira ou selecione um eixo para ajustar a densidade nas duas extremidades da peça.
4. Consulte **Resultados** e **Tensor de inércia**. Ative **Exibir centro de massa** ou **Exibir mapa de densidade**, quando disponível, para inspecionar a peça no visor.

A unidade escolhida na importação define a escala física do modelo. O seletor **Unidade de medida** altera a apresentação dos resultados. O volume é exibido em mm³, cm³ ou m³, o centro de massa em mm, cm ou m e o tensor em kg·mm², kg·cm² ou kg·m². A massa é exibida em kg.

Para obter propriedades físicas coerentes, use um STL que represente um sólido com malha fechada e orientação consistente das faces. A calculadora rejeita arquivos acima de 100 MiB quando o provedor de arquivos informa o tamanho.

### Realidade aumentada

1. Na tela inicial, escolha **Realidade Aumentada** e permita o acesso à câmera. Esse modo requer um dispositivo compatível com ARCore e o Google Play Services para RA.
2. Importe o STL nessa tela e selecione a unidade do arquivo. A escala inicial é derivada dessa unidade.
3. Aponte a câmera para uma superfície e toque na tela para posicionar o modelo. Você pode tocar em outro ponto antes de selecionar **Confirmar**.
4. Arraste para girar o modelo ou use dois dedos para ajustar o tamanho. Use **Reposicionar** ou **Remover** para alterar a colocação.

## Como os cálculos funcionam

Cada face triangular, com vértices $\mathbf a$, $\mathbf b$ e $\mathbf c$, forma um tetraedro orientado com a origem. Seu volume com sinal é calculado pelo produto misto.

$$
V_i = \frac{\mathbf a \cdot (\mathbf b \times \mathbf c)}{6},
\qquad V = \left|\sum_i V_i\right|
$$

A calculadora integra a função de densidade $\rho$ usando a regra de quadratura tetraédrica de Keast de cinco pontos (grau 3). No modo linear, a densidade é interpolada entre os valores definidos para a menor e a maior coordenada do eixo selecionado. A massa e o centro de massa vêm da integral da densidade e dos seus primeiros momentos.

$$
M = \iiint_{\Omega} \rho\,dV,
\qquad \mathbf r_{CM} = \frac{1}{M}\iiint_{\Omega} \mathbf r\,\rho\,dV
$$

O tensor é montado a partir dos momentos de segunda ordem e transferido para o centro de massa pelo teorema dos eixos paralelos. Seus eixos são paralelos aos eixos X, Y e Z do arquivo STL.

Como exemplo, um cubo de 1 m de lado com coordenadas de 0 a 1 m em cada eixo e densidade uniforme de 1 kg/m³ tem volume de 1 m³, massa de 1 kg e centro de massa em $(0{,}5,\ 0{,}5,\ 0{,}5)$ m. Os três termos da diagonal do tensor valem $1/6$ kg·m² e os demais são zero.

## Como executar o projeto

- Android Studio com a plataforma **Android SDK 37** instalada para compilar.
- JDK **25** para o daemon do Gradle, conforme a configuração do projeto. O código Java tem nível de linguagem **11**.
- Dispositivo ou emulador com **Android 7.0 ou superior (API 24+)** e suporte a **OpenGL ES 3.0** para o visualizador.

```bash
git clone https://github.com/ErickSuirenAki/Trabalho-calculo-III.git
cd Trabalho-calculo-III
```

Abra a pasta no Android Studio, aguarde a sincronização do Gradle e execute o módulo `app` em um emulador ou dispositivo conectado. Para compilar o APK de depuração e rodar os testes unitários pelo terminal, use o Gradle Wrapper.

```bash
./gradlew assembleDebug
./gradlew testDebugUnitTest
```

O APK fica em `app/build/outputs/apk/debug/app-debug.apk`. Para executar os testes instrumentados com um dispositivo ou emulador conectado, use `./gradlew connectedDebugAndroidTest`. No Windows, use `gradlew.bat` no lugar de `./gradlew`.

## Tecnologias e organização

O projeto usa **Java**, **AndroidX/AppCompat**, **Material Components**, **OpenGL ES 3.0** com shaders GLSL, **ARCore** e **Gradle**.

| Caminho | Responsabilidade |
| --- | --- |
| [`activities/`](app/src/main/java/com/example/trabalhocalculo3/activities) | Tela inicial, calculadora, fluxo de importação e realidade aumentada. |
| [`mesh/`](app/src/main/java/com/example/trabalhocalculo3/mesh) | Leitura dos arquivos STL e representação da malha triangular. |
| [`mathMotor/`](app/src/main/java/com/example/trabalhocalculo3/mathMotor) | Métodos de cálculo, funções de densidade, quadratura e conversão de unidades. |
| [`graphics/`](app/src/main/java/com/example/trabalhocalculo3/graphics) | Visualizador OpenGL, shaders, marcador do centro de massa e mapa de densidade. |
| [`util/`](app/src/main/java/com/example/trabalhocalculo3/util) | Seleção de arquivos e unidades, identificação de formato e apresentação dos resultados. |
| [`res/`](app/src/main/res) | Layouts, textos, temas e recursos gráficos. |
| [`test/`](app/src/test) e [`androidTest/`](app/src/androidTest) | Testes unitários e instrumentados. |
| [`docs/`](docs) | Documentação acadêmica, incluindo a proposta do projeto e as atas de reunião. |

---

## Equipe

Projeto do curso de **Ciência da Computação** da **Fundação Universidade Federal de Rondônia**, na disciplina **Cálculo III**, no segundo semestre de 2026, com o professor **Rodrigo Duarte de Oliveira Tolêdo**.

- Anna Júlia Oliveira de Sousa
- Bruna Caculakis Santos
- Camila Fernanda de Araujo Silva
- Erick Batista dos Santos
- Lara Pereira Ferreira
- Maurício de Oliveira Pinto Júnior
