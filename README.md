# Analisador Pro Motorista — protótipo Android 0.1

Este pacote contém um projeto-fonte Android inicial em Kotlin.

## Configuração incluída
- Meta líquida: R$ 300/dia
- Alvo de referência: R$ 2,50/km
- Veículo: Onix 1.0, 9 km/l
- Etanol: R$ 4,45/l
- Aluguel: R$ 850/semana
- Trabalho: 5 dias/semana, 10 horas/dia
- Rodagem estimada: 250 km/dia

## Estado real desta entrega
O projeto implementa a tela de configuração e uma bolha flutuante básica com painel demonstrativo.
**Ainda não implementa captura da tela/OCR das ofertas Uber e 99**, cálculo automático por oferta, nem foi compilado/testado como APK neste ambiente. A permissão de sobreposição precisa ser concedida pelo usuário nas configurações do Android.

## Como abrir e compilar
1. Extraia o ZIP.
2. Abra a pasta `AnalisadorProMotorista` no Android Studio.
3. Aguarde a sincronização do Gradle.
4. Compile com Build > Build APK(s).
5. Instale o APK gerado no aparelho Android e conceda a permissão de sobreposição.

## Próximas etapas técnicas
- Implementar fluxo de consentimento MediaProjection e serviço de captura em primeiro plano.
- Integrar OCR local para reconhecer valor, distância e tempo da oferta.
- Calcular distância/tempo total incluindo deslocamento até embarque.
- Estimar combustível, aluguel rateado, lucro/hora e risco de retorno vazio.
- Testar em diferentes versões Android e nas telas reais da Uber e 99.

O app deve apenas recomendar aceitar/recusar. Não automatiza toque, aceite ou cancelamento de corridas.

## Requisitos para compilar
- Android Studio (versão estável recente)
- JDK 17 ou superior (o Android Studio normalmente gerencia o JDK)
- Android SDK Platform 35 e Build Tools instalados pelo SDK Manager
- Conexão com a internet na primeira sincronização para baixar dependências Gradle

## Onde o APK aparece
Depois de abrir o projeto e executar **Build > Build APK(s)**, o Android Studio normalmente salva o APK de depuração em:
`app/build/outputs/apk/debug/app-debug.apk`

Se a sincronização falhar, confira primeiro a versão do Android Gradle Plugin no `build.gradle.kts` e deixe o Android Studio usar o Gradle/JDK recomendado. Este projeto ainda não inclui Gradle Wrapper.
