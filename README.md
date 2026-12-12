# ⚡ Volt · Monitor de Bateria

Um app Android nativo (Kotlin) no estilo do AccuBattery: mede a **corrente da bateria em
tempo real**, calcula quanto de **mAh** você gastou, estima quanto tempo ainda dura,
acompanha **cargas**, **saúde** e mantém um **histórico** — tudo offline, sem internet.

## Funcionalidades

| Aba | O que mostra |
| --- | --- |
| **Descarregando** | Medidor circular de %, estimativas de duração (combinado / com tela / em repouso), corrente em mA e W, uso médio %/h, temperatura, tensão, mAh e Wh gastos na sessão, tempo na tela e em sono profundo |
| **Carregando** | Tempo até 100%, mAh adicionados na sessão, velocidade de carga, temperatura, tensão e resumo da última carga |
| **Saúde** | Status da saúde, capacidade cheia estimada vs. capacidade de projeto (editável), % de saúde, ciclos de carga, contador de carga e sensores |
| **Histórico** | Gráfico do nível nas últimas 24h, totais do dia e lista de sessões de carga/descarga com mAh, Wh, duração e % da tela |

## Como o mAh é medido

1. **Preferência:** delta do *charge counter* (fuel gauge em µAh) — preciso mesmo depois
   de o processador dormir horas.
2. **Fallback:** integração de `|corrente| × tempo` lida via `BatteryManager`
   (`BATTERY_PROPERTY_CURRENT_NOW`).
3. O serviço de primeiro plano amostra a bateria **a cada 2 segundos**, acumula por
   sessão (carga/descarga) e publica um snapshot para a UI.
4. A **capacidade cheia** é aprendida continuamente (`charge_counter / nível`) e pode ser
   comparada à **capacidade de projeto** que você informa na aba Saúde.

> Os valores dependem da qualidade dos sensores do aparelho. Apenas o próprio Android
> expõe essas leituras — nenhum dado sai do seu celular.

## Gerar o APK

O GitHub Actions compila sozinho a cada push:

1. Abra a aba **Actions** do repositório → workflow **Build APK**.
2. Baixe o artefato `Volt-Battery-Lab` (o `.apk` assinado).

Ou localmente (JDK 17 + Android SDK):

```bash
./gradlew assembleRelease
# saída: app/build/outputs/apk/release/app-release.apk
```

## Instalar

1. Copie o APK para o celular.
2. Toque no arquivo e permita **"Instalar de fontes desconhecidas"** quando solicitado.

## Estrutura

```
app/src/main/java/com/gabigod/voltbattery/
├── service/MonitorService.kt   # coleta a cada 2s, integra mAh, notificação
├── data/                       # SQLite (sessões + amostras), prefs, snapshot
├── ui/                         # MainActivity + 4 fragments + views customizadas
└── util/Fmt.kt                 # formatação pt-BR
```

## Notas técnicas

- `minSdk 26` (Android 8), `targetSdk 34`.
- Serviço em primeiro plano (`foregroundServiceType="dataSync"`) + reinício após boot.
- Notificação persistente com %, corrente e temperatura (peça a permissão na 1ª abertura).
- Assinado com o keystore do projeto (`keystore/volt.p12`) para permitir atualizações.
