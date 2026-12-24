# Adaptive Load Balancing and Traffic Management — Kalite modeli

**Sürüm:** 0.1 öneri · **Tarih:** 24 Aralık 2026 · **Kalite değerlendirmesi:** NOT EVALUATED (değerlendirilmedi).
**Kaynak baseline:** `elifnazozgur/adaptive-load-balancing-traffic-management@47b8282436037545334d518511513921d26e7ea2` (`main`).

## Amaç, ürün sınırı ve olgunluk

Java17/Maven deterministik discrete-event simülatörünün strateji seçimi, health monitoring, breaker/retry, metrics ve CSV çıktısını kapsar. Backend/request/clock in-process simülasyondur; gerçek HTTP/TCP hizmet SLAı değerlendirilmez.

Kaynak, JUnit kabul testleri, tasarım ve tarihî acceptance evidence mevcuttur. Yeni kalite modeli current-SHA test koşusu yapıldığı veya mevcut tarihî sonuçların bugün tekrarlandığı iddiası taşımaz.

Bu model kalite nitelikleri (QA) ile ölçülebilir kısıtları (QC) tanımlar. Yeni kabul kuralları öneridir; insan onayı, test başarısı veya kullanım yetkisi oluşturmaz. Mevcut test dosyasının bulunması, bu sürümün yeni QC kapsamının doğrulandığı anlamına gelmez.

## Kaynaklar ve eşiklerin kökeni

- [README.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/README.md).
- [pom.xml](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/pom.xml).
- [docs/assignment-3/sdd-sections/SDD-1-4-System-Overview.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-1-4-System-Overview.md).
- [docs/assignment-3/sdd-sections/SDD-9-13-Implementation-UI-Interfaces-Performance-Errors.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-9-13-Implementation-UI-Interfaces-Performance-Errors.md).
- [docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md).
- [docs/evidence/101-acceptance-campaign.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/evidence/101-acceptance-campaign.md).
- [docs/evidence/90-performance.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/evidence/90-performance.md).
- [docs/evidence/96-extensibility-security.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/evidence/96-extensibility-security.md).

Boyut adları [ISO/IEC 25010:2023 ürün kalite modeli](https://www.iso.org/standard/78176.html) esinlidir; yerel kapsam için seçilmiştir ve standart uygunluğu iddiası taşımaz. [ISO/IEC 25023:2016 ölçüm bağlamı](https://www.iso.org/standard/35747.html) doğrultusunda ölçü ve kabul eşiği ayrılır: ürün, kullanım ve deney koşulu olmadan evrensel sayısal eşik atanmaz.

### Korunan kaynak eşikleri ve parametreleri

| Kaynak değeri | Kapsam ve yorum | Kaynak |
|---|---|---|
| AT-07≤.7s polling,≤1.5s heartbeat;AT-10 recovery≤10.5s | Simulated time, belirtilmiş defaults ve test scope. | [docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md) |
| AT-11 mean availability≥99%;AT-14±.001 | AT-11 her strategy-monitor için seeds42–46 ortalaması;AT-14 summary arithmetic. | [docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md) |
| AT-15 10^6requests≤60s;AT-16 select50backends≤1µs | Mevcut kabul eşikleri; donanım notu ve ölçüm contexti korunur. | [docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md) |
| AT-17 line coverage≥70%;AT-18≤2 production file | Mevcut build ve extensibility kabul sınırları. | [docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md) |
| Timeout2s/attempt;2 ek retry;queue100;breaker5 failure/2s;slow-start10s;EWMA alpha .2 | Simulator defaults; gerçekte network timeout yok, modeled contracts. | [docs/assignment-3/sdd-sections/SDD-1-4-System-Overview.md](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-1-4-System-Overview.md) |

## Kalite nitelikleri (quality attributes)

| QA kimliği | Nitelik ve boyut | Kritiklik | Projeye özgü gerekçe |
|---|---|---|---|
| QA-ALB-01 | Yönlendirme ve tek final outcome / functional suitability | Kritik | Retry/timeout aynı isteğin iki kez tamamlanmasına yol açmamalı. |
| QA-ALB-02 | Arıza tespiti ve recovery / reliability | Kritik | Observed DOWN sonrası trafik ve recovery gecikmesi tanımlı olmalı. |
| QA-ALB-03 | Breaker ve bounded retry / reliability | Yüksek | OPEN/HALF_OPEN geçişleri gereksiz backend denemesini önlemeli. |
| QA-ALB-04 | Deterministik ölçüm ve export / reliability / compatibility | Kritik | Locale/seed çıktı farkı kıyaslamayı bozar. |
| QA-ALB-05 | Metrik doğruluğu / functional suitability | Kritik | Başarılı istek latency paydası availabilityden ayrı olmalı. |
| QA-ALB-06 | Ölçülen performans / performance efficiency | Yüksek | Mevcut AT eşikleri gerçek referans ortamı içinde korunmalı. |
| QA-ALB-07 | Test edilebilirlik ve modüler değişim / maintainability / flexibility | Yüksek | Yeni strateji küçük değişimle eklenebilmeli; package cycle oluşmamalı. |
| QA-ALB-08 | CLI sağlamlığı ve bağımlılık sınırı / interaction capability / security | Yüksek | Geçersiz girdi ve başarısız run kampanyayı yanıltmamalı. |

Kritik: yanlış yetki/karar, veri veya bilimsel sonuç bütünlüğünü etkiler. Yüksek: çekirdek işlev veya yeniden üretim engeli. Orta: bakım/deney maliyeti. Bunlar yerel önceliklerdir; sertifikasyon sınıfı değildir.

## Kalite kısıtları (quality constraints) ve doğrulama

Her satırın karar kapsamı belirtilen fixture/korpuştur. Zorunlu öneri kuralında tek ihlal FAIL; eksik test, çalıştırılmayan ortam veya eksik kanıt NOT EVALUATED/BLOCKED olur. Atlanan bir test PASS sayılmaz. `calibration-required` kaydı için bütçe onaylanmadan performans kabulü kapatılamaz.

### QC-ALB-01 — Tek final outcome ve yönlendirme

- **Bağ:** QA-ALB-01. **Eşik kökeni:** `proposed`.
- **Metrik / birim:** Birden fazla/eksik completion ve DOWN sonrası dispatch / istek. **Ölçüm koşulu:** SERVER_FAILURE/BURST,5 strategy×2 monitor; timeout ve late completion fixtureları.
- **Kabul / karar kuralı:** Bir logical request tek final outcome taşır; observed DOWN sonrası dispatch = 0; retry attempts final metrics ile karışmaz.
- **Gereksinim izi:** [AT-01](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı; [AT-03](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı; [AT-08](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT08NoTrafficToDownBackendTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT08NoTrafficToDownBackendTest.java). Yeni koşu kaydı gereklidir.
- **PLANNED test `T-ALB-01`:** AT-01/03 source contractına göre timeout/late callback independent recorder; bu yeni genişletme PLANNED. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-02 — Detection bound

- **Bağ:** QA-ALB-02. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Maksimum observed detection delay (s, simulated). **Ölçüm koşulu:** AT-07 testindeki SERVER_FAILURE, strategy×monitor×seeds42–46 ve defaults.
- **Kabul / karar kuralı:** Polling ≤.7s, heartbeat ≤1.5s her tanımlı koşuda; gerçek network süresi olarak yorumlanmaz.
- **Gereksinim izi:** [AT-07](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT07FailureDetectionBoundTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT07FailureDetectionBoundTest.java). Yeni koşu kaydı gereklidir.

### QC-ALB-03 — Recovery bound ve ramp

- **Bağ:** QA-ALB-02. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Recovery s, admission factor (birimsiz). **Ölçüm koşulu:** AT-10 state/slow-start fixtureları; default10s window, phase boundaryları.
- **Kabul / karar kuralı:** Yalnız izinli health transitions; admission .1→1.0 doğrusal; tanımlı koşuda recovery≤10.5s.
- **Gereksinim izi:** [AT-10](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT10HealthTransitionsTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT10HealthTransitionsTest.java). Yeni koşu kaydı gereklidir.

### QC-ALB-04 — Availability kabulünün doğru paydası

- **Bağ:** QA-ALB-02. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Seeds42–46 mean availability (%) / strategy-monitor. **Ölçüm koşulu:** SERVER_FAILURE, defaults, breaker/retry açık;5 strategy×2 monitor, her hücre5 seed.
- **Kabul / karar kuralı:** Her strategy-monitor hücresinin mean availability≥99%; tüm workloadlar veya her tek koşu için evrensel garanti diye genellenmez.
- **Gereksinim izi:** [AT-11](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT11AvailabilityUnderServerFailureTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT11AvailabilityUnderServerFailureTest.java). Yeni koşu kaydı gereklidir.

### QC-ALB-05 — Breaker state ve retry bütçesi

- **Bağ:** QA-ALB-03. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** OPEN sırasında forwarding, HALF_OPEN trial ve attempt / request. **Ölçüm koşulu:** 5 counted consecutive failure;2s cooldown;success/fail trial;late callback.
- **Kabul / karar kuralı:** 5 failure sonrası OPEN;OPEN forwarding = 0;cooldown sonrası tek trial;success→CLOSED,fail→OPEN;2 ek retry/2s attempt varsayımı preserved.
- **Gereksinim izi:** [AT-09](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT09CircuitBreakerTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT09CircuitBreakerTest.java); [src/test/java/com/bil482/loadbalancer/resilience/CircuitBreakerProxyTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/resilience/CircuitBreakerProxyTest.java). Yeni koşu kaydı gereklidir.
- **PLANNED test `T-ALB-05`:** Retry/timeout budget için mevcut SDD semantiğini doğrulayan matrix; queue-full/timeouts breaker failure counterıyla karıştırılmaz. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-06 — Deterministik saat ve CSV

- **Bağ:** QA-ALB-04. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** CSV byte diff ve event order mismatch / repeat. **Ölçüm koşulu:** Aynı config/seed/revision;tr-TR ve en-US;aynı sanal zamanda callbackler.
- **Kabul / karar kuralı:** CSV içerik byte diff = 0;locale diff = 0;event order(time,sequence);timestamp filename farklı olabilir.
- **Gereksinim izi:** [AT-13](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı; [AT-19](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT13ReproducibleCsvTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT13ReproducibleCsvTest.java); [src/test/java/com/bil482/loadbalancer/AT19CsvLocaleTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT19CsvLocaleTest.java); [src/test/java/com/bil482/loadbalancer/engine/EventSchedulerTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/engine/EventSchedulerTest.java). Yeni koşu kaydı gereklidir.

### QC-ALB-07 — Özet ve ham metrik tutarlılığı

- **Bağ:** QA-ALB-05. **Eşik kökeni:** `existing source + proposed`.
- **Metrik / birim:** Mean/SD farkı; kayıp/çift final outcome sayısı. **Ölçüm koşulu:** Aynı raw per-run metrics ve5 seed;success latency ile all-outcome availability ayrı.
- **Kabul / karar kuralı:** AT-14 mean/SD mutlak fark≤.001;reported rows expected run matrixe eşit;per-run P99 ortalaması pooled P99 diye sunulmaz.
- **Gereksinim izi:** [AT-12](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/README.md); kaynakta tanımlı; [AT-14](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/experiment/AT14SummaryStatisticsTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/experiment/AT14SummaryStatisticsTest.java). Yeni koşu kaydı gereklidir.
- **PLANNED test `T-ALB-07`:** Independent denominator/oracle ve partial run row-count regression. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-08 — Whole-process runtime ve dispatch performansı

- **Bağ:** QA-ALB-06. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Wall s /10^6requests;ns/op select. **Ölçüm koşulu:** AT-15 tek süreç ve AT-16 JMH50 backend; mevcut measurement komutları, CPU/OS/JDK/heap açık kaydedilir.
- **Kabul / karar kuralı:** Kaynak AT-15≤60s;AT-16≤1µs (=1000ns/op) korunur. Referans ortam değişirse yeni koşu gerek; tarihî cloud/laptop ölçümü güncel PASS değildir.
- **Gereksinim izi:** [AT-15](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/README.md); kaynakta tanımlı; [AT-16](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/README.md); kaynakta tanımlı.
- **PLANNED test `T-ALB-08`:** Mevcut docs/evidence/90-performance.md komutlarını belirtilmiş ortamda yeniden yürüt;raw JMH JSON ve wall-clock tekrarları; review olmadan eşiği değiştirme. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-09 — Coverage ve bağımlılık graphı

- **Bağ:** QA-ALB-07. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Line coverage (%), package cycle count. **Ölçüm koşulu:** mvn verify ve tools/package_deps.py;repo baseline build scope.
- **Kabul / karar kuralı:** Line coverage≥70%;package cycle = 0;required CI matrix sonuçları aynı revisiona bağlı; testsiz veya tüm-skip durum PASS sayılmaz.
- **Gereksinim izi:** [AT-17](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **PLANNED test `T-ALB-09`:** Mevcut Maven/JaCoCo ve package_deps komutunun raw raporu; yeni test yazımı bu model kapsamında tamamlanmış değil. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-10 — Strateji genişletme maliyeti

- **Bağ:** QA-ALB-07. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Değişen production file sayısı / yeni strategy. **Ölçüm koşulu:** AT-18 test-only dummy strategy exercise;aynı extension boundary.
- **Kabul / karar kuralı:** Yeni strategy için production dosyası≤2;listener ekleme publisher değişikliği gerektirmez; ölçüm actual diffden alınır.
- **Gereksinim izi:** [AT-18](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/README.md); kaynakta tanımlı.
- **PLANNED test `T-ALB-10`:** docs/evidence/96-extensibility-security.md örneğini ayrı fixture/diff ile tekrar et. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-11 — CLI ve başarısız run görünürlüğü

- **Bağ:** QA-ALB-08. **Eşik kökeni:** `existing source + proposed`.
- **Metrik / birim:** Unhandled exception/başlatılmış invalid run/missing expected row. **Ölçüm koşulu:** AT-22 100-run matrix ve20invalid inputs; injected failure;unwritable output.
- **Kabul / karar kuralı:** Unhandled exception = 0;invalid input exit2 ve run = 0;output error exit3;başarısız run diğerlerini durdurmaz ve kampanya eksik satırı başarı saymaz.
- **Gereksinim izi:** [AT-22](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/docs/assignment-3/sdd-sections/SDD-14-17-Testability-Deployment-ChangeLog-FutureWork.md); kaynakta tanımlı.
- **Mevcut doğrulama başlangıcı:** [src/test/java/com/bil482/loadbalancer/AT22RobustnessTest.java](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/src/test/java/com/bil482/loadbalancer/AT22RobustnessTest.java). Yeni koşu kaydı gereklidir.
- **PLANNED test `T-ALB-11`:** Injected failure isolasyonu ve independent expected run-count kontrolü;exit = 0 tek başına campaign PASS değildir. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

### QC-ALB-12 — Runtime dependency ve repo kontrol sınırı

- **Bağ:** QA-ALB-08. **Eşik kökeni:** `existing source`.
- **Metrik / birim:** Application open socket, unpinned dependency, doğrulanmamış kontrol / inceleme. **Ölçüm koşulu:** Normal simulator JAR ile opsiyonel JMH ayrı;current repository setting review.
- **Kabul / karar kuralı:** Normal runtime socket = 0 ve dependency pins korunur;JMH control socket ölçüm aracıdır. Branch protection ancak güncel read-only evidence varsa doğrulanmış yazılır.
- **Gereksinim izi:** [AT-21](https://github.com/elifnazozgur/adaptive-load-balancing-traffic-management/blob/47b8282436037545334d518511513921d26e7ea2/README.md); kaynakta tanımlı.
- **PLANNED test `T-ALB-12`:** AT-21 artifact/dependency inspection ve gerçek current settings evidence;historical partial durumunu current doğrulanmış sayma. Bu kimlik plan kaydıdır; mevcut dosya veya tamamlanmış test değildir.

## Kanıt, sorumluluk ve kabul kapısı

| Rol | Sorumluluk ve karar |
|---|---|
| Proje bakım sorumlusu | QA/QC kapsamını, arayüzleri ve sürümü gözden geçirir; test planını uygulanabilir işe dönüştürür. Kişi ataması bu belgeyle yapılmaz. |
| Bağımsız kalite inceleyicisi | Beklenen sonuç/oracle ve sınır vakalarını kontrol eder; başarısız ve atlanan koşuları inceler; gereksinim–QC–test–kanıt izini doğrular. |
| Alan/araştırma sorumlusu | Kalibrasyon veri/iş yükünü, ürün sınırını ve kabul bütçesini doğrulayıcı deneyden önce sürümler; yorum ve kullanım iddialarını onaylar. |

Her değerlendirme kaydı: QC kimliği, kaynak ve test commit SHA, test/komut, bağımlılık/ortam, fixture veya veri sürümü, seed/tekrar planı, ham çıktı bağlantısı, gözlenen değer ve birim, dondurulmuş eşik kaynağı, PASS/FAIL/BLOCKED/NOT EVALUATED, bağımsız inceleme ve varsa açık kusur bağlantısı içerir. Sonucun hazır metrik veya açıklamadan değil ham kayıttan yeniden hesaplanması beklenir.

İzlenebilirlik zinciri: kaynak gereksinim → QA → QC → mevcut test veya PLANNED test → aynı SHA koşu kaydı → inceleme kararı. Bu modelin ilk durumunda yeni QC kayıtlarının tamamı NOT EVALUATED durumundadır; kaynaklarda raporlanmış eski sonuçlar ayrı tarihi kanıttır. Gerekli bütçe/uygulama tamamlanmadan kalite kabulü veya yayın iddiası kapatılamaz.

## Ödünleşimler ve açık kararlar

- Başarılı-request latency tek başına reliability değildir; availability ve final outcomes birlikte okunur.
- Daha sık health monitoring tespit süresini düşürürken message cost artırır; sweep interval ve heartbeat timeout3×interval aynı koşulda raporlanır.
- Deterministik single-thread simulation gerçek concurrent service capacity ölçümü değildir.
- [101 acceptance evidence](../../docs/evidence/101-acceptance-campaign.md) 3 Aralık2026 release candidate `152f0e9` için tarihî 21 Pass/1 Partial kaydı içerir. Burada testler tekrar koşturulmadı; yeni model current-SHA PASS üretmez. AT-21 private-plan notu tarihî kayıttır; bugünkü public repo koruma durumunu kanıtlamaz.
- Bu belge yalnız bu public deponun kaynaklarına ve genel kalite modelleme kavramlarına dayanır; dış/private portföy bilgisi içermez. README issue/branch/PR ve teammate review kuralı korunur.

Model değişikliği, veri/arayüz/algoritma veya çalışma ortamı değiştiğinde etkilenen QC kayıtlarını yeniden değerlendirmeyi gerektirir. Eşik gevşetmesi gerekçesi ve bağımsız inceleme kaydıyla sürümlenir; önceki başarısız kanıt silinmez.
