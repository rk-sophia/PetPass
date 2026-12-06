# 🐾 PetPass — Plataforma de Agendamento e Check-in para Cuidados Pet

O **PetPass** é um aplicativo Android nativo desenvolvido em Java com integração em tempo real ao Firebase, criado para conectar tutores de pets a estabelecimentos parceiros (banho, tosa estética, lojas e serviços veterinários) por meio de um sistema de reservas, geolocalização, validação de check-in por QR Code e gamificação de frequência.

---

## 📖 História do Desenvolvimento e Superação Técnica

A construção deste repositório representa um **recomeço estratégico** na trajetória do projeto. Anteriormente, o desenvolvimento havia estagnado em um repositório inicial devido a bloqueios críticos de arquitetura, sincronização de dependências e erros persistentes de ambiente que impediam a evolução das funcionalidades principais. 

Diante do prazo de entrega e da necessidade de entregar um produto funcional e estável, optou-se pela decisão difícil, porém necessária, de **descartar integralmente o repositório anterior e recomeçar a estrutura do zero**. Esse novo ciclo permitiu reescrever o fluxo de dados com mais clareza, corrigir falhas de ciclo de vida das telas e transformar cada obstáculo técnico em uma solução definitiva:

* **Persistência e Sincronização de Estado (Dashboard):** Superação de falhas de atualização em tempo real na tela inicial (`HomeActivity`), garantindo que agendamentos salvos no Firestore permaneçam visíveis com data e horário exatos após reinicializações e retornos de tela (`onResume`), além de gestão completa para visualização e cancelamento de reservas por pet.
* **Geolocalização e Busca em Tempo Real:** Substituição de endereços estáticos por autocompletar dinâmico via API **OpenStreetMap (Nominatim)** e integração direta com o **Google Maps** via *URI Intents* para traçar rotas até os pet shops.
* **Check-in Inteligente com QR Code e Fallback Manual:** Implementação da biblioteca **ZXing** com tratamento obrigatório de permissões de câmera em tempo de execução (`ActivityResultLauncher`), acompanhada de validação por código manual e atualização automática do contador de frequência e ranking do pet.
* **Resiliência de Ambiente e Deploy:** Resolução de conflitos de módulos Gradle, ajustes de layout XML para diferentes densidades de tela e superação de limitações de armazenamento em dispositivos físicos e emuladores durante os testes finais.

---

## 🚀 Funcionalidades Principais

* **Autenticação e Perfil do Tutor:** Login e cadastro integrados ao **Firebase Authentication**, com suporte a múltiplos pets por conta.
* **Gestão de Pets:** Cadastro completo com espécie, raça, porte e idade, com seletor dinâmico na tela inicial que adapta o painel inteiro ao pet escolhido.
* **Busca e Agendamento de Serviços:** Pesquisa de pet shops parceiros, escolha de serviço, data (`DatePickerDialog`), horário e opção de exportar o compromisso diretamente para a agenda nativa do celular (`CalendarContract`).
* **Gerenciamento de Reservas:** Visualização rápida de todos os agendamentos ativos por pet e estabelecimento, com opção de cancelamento em um toque.
* **Check-in via QR Code:** Leitura de QR Code pela câmera ou digitação de código de validação do estabelecimento, atualizando o status do atendimento para `CONCLUIDO`.
* **Ranking & Frequência:** Sistema de progressão de níveis (*Pet Iniciante*, *Pet Frequente*, *Pet Explorador* e *Pet VIP*) baseado no histórico real de check-ins concluídos.

---

## 🛠️ Tecnologias Utilizadas

* **Linguagem:** Java (Android SDK)
* **Backend & Banco de Dados:** Firebase Authentication & Cloud Firestore
* **Leitura de QR Code:** ZXing Android Embedded (`journeyapps:zxing-android-embedded`)
* **Mapas & Geocodificação:** OpenStreetMap Nominatim API & Google Maps Intents
* **Interface:** XML Layouts, Material Components & AndroidX

---

## ⚙️ Como Executar o Projeto

1. Clone este repositório:
   ```bash
   git clone [https://github.com/seu-usuario/PetPass.git](https://github.com/seu-usuario/PetPass.git)


## 👩‍💻 Autoria

Desenvolvido como Projeto Integrador (SENAI — 2026). Uma prova de que recomeçar com foco e persistência transforma bloqueios técnicos em entrega real.
