# تسجيل بيانات الموظفين — Court Registration

صفحة واحدة: الموظف يختار المحكمة من القائمة، يكتب اسمه ورقم الواتساب، ويضغط حفظ.
السيرفر بيضيف لوحده: **الراوتر جيت واي**، **ماك الراوتر**، **آي بي الجهاز**، **ماك الجهاز**.

Javalin + SQLite (WAL) في جرة واحدة (fat jar) — مفيش قاعدة بيانات تحتاج تركيب، ولا Tomcat.

---

## 1) التشغيل على أوبنتو (السيرفر)

**المطلوب:** Java 11 أو أحدث.

```bash
sudo apt update && sudo apt install -y openjdk-17-jre-headless
```

**التركيب:**

```bash
sudo mkdir -p /opt/court-registration
sudo cp court-registration.jar /opt/court-registration/
sudo cp courts.csv /opt/court-registration/            # ملف أسماء المحاكم (تعدّله من هنا)
sudo cp court-registration.service /etc/systemd/system/

sudo useradd --system --no-create-home --shell /usr/sbin/nologin courts 2>/dev/null || true
sudo chown -R courts:courts /opt/court-registration

sudo systemctl daemon-reload
sudo systemctl enable --now court-registration
```

**للتأكد إنه شغال:**

```bash
systemctl status court-registration
journalctl -u court-registration -f
curl http://localhost:8080/health        # بيرجع ok
```

بعد كده افتح من أي جهاز على الشبكة: `http://<آي-بي-السيرفر>:8080`

**أوامر مفيدة:**

```bash
sudo systemctl restart court-registration     # بعد تعديل courts.csv
sudo systemctl stop court-registration
```

**لو عايز تشغّله يدوي بدون خدمة:**

```bash
cd /opt/court-registration
java -jar court-registration.jar --port 8080
```

---

## 2) التشغيل على ويندوز

1. ركّب Java 11 أو أحدث (مثلًا من https://adoptium.net).
2. حط `court-registration.jar` و `run.bat` و `courts.csv` في فولدر واحد.
3. دبل كليك على `run.bat`.

هيفتح نافذة سوداء فيها العنوان اللي تفتح بيه الصفحة، مثل:
`http://192.168.1.10:8080`

لو عايز الصفحة تتفتح لوحدها: افتح المتصفح على العنوان ده.

**ملاحظة:** سيب نافذة الـ cmd مفتوحة، هي السيرفر. لما تقفلها البرنامج بيقف.

---

## 3) أسماء المحاكم — ملف `courts.csv`

الملف ده هو قائمة المحاكم اللي بتظهر في القائمة المنسدلة.

- اسم المحكمة في كل سطر، سطر واحد لكل محكمة.
- الأسطر اللي تبدأ بـ `#` بيتجاهلها البرنامج (تعليقات).
- الملف لازم يكون **UTF-8**.
- بعد ما تعدّل الملف: أعد تشغيل البرنامج (`sudo systemctl restart court-registration` على أوبنتو، أو اقفل `run.bat` وافتحه تاني).
- تقدر تزوّد أو تقلل العدد — مش لازم 38 بالظبط.

الملف بيتقرأ من أول مكان موجود فيه بالترتيب ده:
1. `-Dcourts.csv=...` أو متغير البيئة `COURTS_CSV`
2. `courts.csv` في فولدر التشغيل (اللي جنب الجرة عادةً)
3. `courts.csv` في فولدر البيانات (`--data`)
4. `courts.csv` اللي جنب الجرة

أول مرة البرنامج يشتغل وميلاقيش الملف، بينسخ النسخة اللي جوّه الجرة (38 سطر مؤقت) جنب الجرة، وبعدها تعدّلها.

**مهم:** السجلات بتحتفظ باسم المحكمة وقت التسجيل. لو غيّرت اسم محكمة أو شلتها بعدين، السجلات القديمة بتفضل زي ما هي.

---

## 4) البيانات اللي بتتسجل

| العمود | إزاي بيتجاب |
|---|---|
| المحكمة | الموظف بيختارها من القائمة |
| اسم الموظف | بيكتبه (لازم يكون فريد) |
| رقم الواتساب | بيكتبه (11 رقم بالظبط، وفريد) |
| الراوتر جيت واي | السيرفر بيعمل traceroute ناحية آي بي الجهاز، وأول قفزة هي الجيت واي |
| ماك الراوتر | من جدول الجيران (neighbour table) بتاع السيرفر للجيت واي ده |
| آي بي الجهاز | من الطلب نفسه (عنوان الجهاز اللي فتح الصفحة) |
| ماك الجهاز | من جدول الجيران بتاع السيرفر لآي بي الجهاز |
| وقت التسجيل | وقت الحفظ |

**المتصفح مابيقراش أي حاجة من دول** — كله من السيرفر. واللي مابيتقراش بيتسجل **فاضي**، والحفظ بيكمل عادي.

### الحدود اللي لازم تعرفها

- **الجيت واي:** لو الجهاز على نفس شبكة السيرفر، مفيش راوتر بينهم، فالبرنامج بياخد جيت واي الشبكة (default gateway بتاع السيرفر نفسه) — وهو نفس راوتر الشبكة. لو الجهاز على شبكة تانية، أول قفزة في الـ traceroute هي الراوتر.
- **ماك الراوتر والجهاز:** بيتقروا من جدول الجيران، وده بيبقى فيه بيانات للأجهزة اللي على نفس الشبكة (نفس الـ LAN) اللي السيرفر كلّمها. جهاز على شبكة تانية ورا راوتر: ماكه غالبًا هيتسجل فاضي، وماك الراوتر هيتسجل من جدول الجيران لو السيرفر بيكلّم الراوتر ده.
- **traceroute:** لازم يكون مركّب على أوبنتو: `sudo apt install traceroute`. لو مش موجود، البرنامج بيجرّب `ip route get` وبعدين الجيت واي الافتراضي. على ويندوز بيستخدم `tracert` و `arp` الموجودين أصلًا.
- **IPv6:** الحسابات دي بتشتغل على IPv4. لو الجهاز جاي بـ IPv6 بس، الحقول دي بتتسجل فاضية.

---

## 5) القواعد

- **اسم الموظف فريد** — على مستوى قاعدة البيانات، مش بس الصفحة. المقارنة بتتجاهل المسافات و الهمزات (أحمد = احمد) والتشكيل.
- **رقم الواتساب فريد** — 11 رقم بالظبط، أرقام إنجليزي (بيتحوّل تلقائيًا لو كتبت أرقام عربي ٠١٢).
- **المحكمة والجيت واي وماك الراوتر بيتكرروا عادي** — أكتر من جهاز ورا نفس الراوتر.
- **نفس الجهاز (نفس الآي بي) مسجّل قبل كده:** الصفحة بتحذّر إن الجهاز مسجّل باسم كذا وتطلب تأكيد. لو أكدت، بيتسجل الموظف التاني على نفس الجهاز — مسموح.

---

## 6) قاعدة البيانات والنسخ الاحتياطي

- الملف: `court-registration.db` (جنب الجرة أو في فولدر `--data`).
- SQLite بوضع WAL، فبيبقى جنبه ملفين مؤقتين `-wal` و `-shm` — طبيعي، متمسحهمش وانت شغال.
- **نسخة احتياطية:**

```bash
sudo systemctl stop court-registration
sudo cp /opt/court-registration/court-registration.db /root/court-registration-$(date +%F).db
sudo systemctl start court-registration
```

- **تصدير CSV** (يفتح في Excel بالعربي): من المتصفح
  `http://<السيرفر>:8080/api/records.csv`

---

## 7) خيارات التشغيل

```bash
java -jar court-registration.jar --port 8080          # البورت (افتراضي 8080)
java -jar court-registration.jar --data /var/lib/court # مكان قاعدة البيانات و courts.csv
java -jar court-registration.jar --trust-proxy        # لو ورا reverse proxy، يقرأ آي بي العميل من X-Forwarded-For
```

أو بمتغيرات بيئة: `PORT`, `DATA_DIR`, `TRUST_PROXY=true`, `COURTS_CSV=/path/courts.csv`.

---

## 8) الـ API

| الطلب | الوظيفة |
|---|---|
| `GET /` | الصفحة |
| `GET /api/courts` | قائمة المحاكم |
| `POST /api/register` | حفظ تسجيل — JSON: `{courtId, name, phone, confirmDevice}` |
| `GET /api/records.csv` | كل التسجيلات CSV |
| `GET /health` | فحص إن السيرفر شغال |

---

## 9) البناء من السورس

```bash
mvn package
# الناتج: target/court-registration.jar
```

Java 11+ و Maven 3.8+.

## How the automatic fields are resolved (English)

- **Client IP:** the request's remote address (`X-Forwarded-For` only with `--trust-proxy`).
- **Router gateway:** `ip route get <client>` on Linux when it reports a `via`; otherwise the first hop of `traceroute -n -q 1 -m 2 <client>` (Windows: `tracert -d -h 2`). When the client is on the server's own subnet there is no hop between them, so the LAN router (the server's default gateway) is recorded instead.
- **Router MAC / device MAC:** the server's neighbour table (`ip neigh show <ip>`, falling back to `arp -n`; Windows `arp -a`). Entries exist only for hosts on the same link.
- Every lookup is best-effort and time-bounded (a few seconds); an unresolved field is stored as NULL and the save still succeeds.

## License

Internal use. No warranty.
