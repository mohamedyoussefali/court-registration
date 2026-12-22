package com.courts.registry;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The admin page: a password screen and, behind it, the table of registrations.
 *
 * Same identity as the registration page on purpose — the ministry labels, the emblem, the gold
 * band, the card, JF Flat, the footer and the year from the machine clock — so the two pages read
 * as one system. Rendering happens on the server; the only JavaScript is the modal plumbing and
 * the Wezarti confirm before a delete.
 */
final class AdminView {

    /** The court file the last read or re-read used, shown in the banner so the path is never a guess. */
    static String lastCourtsFile = "";

    /** One list for the table and the spreadsheet, so the two can never drift apart. */
    static final List<String> COLUMNS = List.of(
            "م", "المحكمة", "اسم الموظف", "رقم الواتساب",
            "عنوان IP الجهاز", "بوابة الشبكة", "وقت التسجيل");

    private AdminView() {
    }

    // ------------------------------------------------------------------ login

    static String login(int year, String error) {
        StringBuilder sb = new StringBuilder(head("لوحة الإدارة — وزارة العدل"));
        sb.append("<body>\n<div class=\"band\"></div>\n<main class=\"page\">\n");
        sb.append("<section class=\"card narrow\">\n");
        sb.append("<img class=\"emblem\" src=\"/assets/emblem.png\" alt=\"شعار وزارة العدل\">\n");
        sb.append("<div class=\"org\">جمهورية مصر العربية — وزارة العدل</div>\n");
        sb.append("<div class=\"sector\">قطاع التفتيش القضائي</div>\n");
        sb.append("<div class=\"rule\"></div>\n");
        sb.append("<form class=\"login-form\" method=\"post\" action=\"/admin/login\" autocomplete=\"off\">\n");
        sb.append("<label class=\"label\" for=\"password\">كلمة المرور</label>\n");
        sb.append("<input class=\"input\" id=\"password\" name=\"password\" type=\"password\"")
          .append(" autocomplete=\"current-password\" autofocus required>\n");
        if (error != null && !error.isEmpty()) {
            sb.append("<div class=\"error\">").append(esc(error)).append("</div>\n");
        }
        sb.append("<button class=\"btn\" type=\"submit\">دخول</button>\n");
        sb.append("</form>\n");
        sb.append("</section>\n");
        sb.append(footer(year));
        sb.append("</main>\n</body>\n</html>\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------- table

    static String page(int year,
                       List<Map<String, Object>> rows,
                       List<Map<String, Object>> courts,
                       List<Map<String, Object>> toolFiles,
                       Map<String, Object> summary,
                       Set<String> releasedIps,
                       boolean updateMode,
                       String gatewayOverride, String detectedGateway,
                       String qName, String qPhone, Long courtId,
                       int filtered, int total, int pageNo, int pageSize,
                       String message) {
        StringBuilder sb = new StringBuilder(head("لوحة الإدارة — وزارة العدل"));
        sb.append("<body class=\"admin\">\n<div class=\"band\"></div>\n<main class=\"page\">\n");
        sb.append("<section class=\"card wide\">\n");
        sb.append("<div class=\"head-row\">\n");
        sb.append("<img class=\"emblem small\" src=\"/assets/emblem.png\" alt=\"شعار وزارة العدل\">\n");
        sb.append("<div class=\"head-text\"><div class=\"org\">جمهورية مصر العربية — وزارة العدل</div>")
          .append("<div class=\"sector\">قطاع التفتيش القضائي</div>")
          .append("<h1>بيانات الموظفين المسجلين</h1></div>\n");
        sb.append("<form method=\"post\" action=\"/admin/logout\" class=\"logout\">")
          .append("<button class=\"btn ghost\" type=\"submit\">خروج</button></form>\n");
        sb.append("</div>\n<div class=\"rule\"></div>\n");

        String flash = flash(message);
        if (!flash.isEmpty()) sb.append(flash);

        sb.append("<div class=\"updmode ").append(updateMode ? "on" : "off").append("\">")
          .append("<span class=\"updlabel\">وضع التحديث</span>")
          .append("<span class=\"pill ").append(updateMode ? "on" : "off").append("\">")
          .append(updateMode ? "شغّال" : "مقفول").append("</span>")
          .append("<span class=\"updnote\">")
          .append(updateMode
                  ? "الموظف اللي جهازه سجّل قبل كده بيفتح الفورم تاني متعبّي ببياناته، والحفظ بيعدّل سجله."
                  : "الموظف اللي جهازه سجّل قبل كده بيشوف كارت «تم تسجيل محكمتك بالفعل» ومفيش فورم.")
          .append("</span>")
          .append("<form method=\"post\" action=\"/admin/update-mode\">")
          .append("<input type=\"hidden\" name=\"value\" value=\"").append(updateMode ? "0" : "1").append("\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"")
          .append(esc(queryString(qName, qPhone, courtId, pageSize))).append("\">")
          .append("<button class=\"btn small\" type=\"submit\">")
          .append(updateMode ? "اقفل وضع التحديث" : "افتح وضع التحديث").append("</button>")
          .append("</form></div>\n");

        sb.append("<div class=\"gwbox\">")
          .append("<span class=\"updlabel\">بوابة الشبكة</span>")
          .append("<span class=\"pill ").append(gatewayOverride.isEmpty() ? "on" : "off").append("\">")
          .append(gatewayOverride.isEmpty() ? "تلقائي" : "يدوي").append("</span>")
          .append("<form method=\"post\" action=\"/admin/gateway\">")
          .append("<input class=\"input mono\" name=\"value\" dir=\"ltr\" maxlength=\"15\"")
          .append(" value=\"").append(esc(gatewayOverride)).append("\"")
          .append(" placeholder=\"").append(esc(detectedGateway == null ? "" : detectedGateway)).append("\">")
          .append("<button class=\"btn small\" type=\"submit\">حفظ</button>")
          .append("<input type=\"hidden\" name=\"back\" value=\"")
          .append(esc(queryString(qName, qPhone, courtId, pageSize))).append("\">")
          .append("</form>")
          .append("<form method=\"post\" action=\"/admin/gateway\">")
          .append("<input type=\"hidden\" name=\"value\" value=\"\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"")
          .append(esc(queryString(qName, qPhone, courtId, pageSize))).append("\">")
          .append("<button class=\"btn ghost small\" type=\"submit\">تلقائي</button>")
          .append("</form>")
          .append("<form method=\"post\" action=\"/admin/gateway-fill\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"")
          .append(esc(queryString(qName, qPhone, courtId, pageSize))).append("\">")
          .append("<button class=\"btn ghost small\" type=\"submit\">تعبئة التسجيلات الفاضية</button>")
          .append("</form>")
          .append("<span class=\"updnote\">")
          .append(gatewayOverride.isEmpty()
                  ? "القيمة المكتشفة على السيرفر: " + esc(detectedGateway == null || detectedGateway.isEmpty()
                    ? "مش معروف" : detectedGateway)
                    + ". لو غلط، اكتب البوابة الصح واضغط حفظ، وهتتسجل لكل التسجيلات الجديدة."
                  : "كل التسجيلات الجديدة بتاخد البوابة دي بدل القيمة التلقائية. اضغط «تلقائي» عشان ترجع للكشف.")
          .append("</span></div>\n");

        sb.append("<div class=\"summary\">")
          .append(scard("المحاكم المسجّلة", str(summary.get("courtsRegistered"))
                  + " <small>من " + str(summary.get("courtsTotal")) + "</small>"))
          .append(scard("الموظفون المسجلون", str(summary.get("employees"))))
          .append(scard("تسجيلات النهاردة", str(summary.get("today"))))
          .append(scard("محاكم متاحة للتسجيل", str(summary.get("courtsOpen"))))
          .append("</div>\n");
        sb.append("<div class=\"stats\">")
          .append("<span>عدد النتائج الحالية: <b>").append(filtered).append("</b></span>")
          .append("<span>إجمالي المسجلين: <b>").append(total).append("</b></span>")
          .append("</div>\n");

        sb.append("<form class=\"filters\" method=\"get\" action=\"/admin\">\n");
        sb.append("<div class=\"field\"><label for=\"q\">الاسم</label>")
          .append("<input class=\"input\" id=\"q\" name=\"q\" value=\"").append(esc(qName)).append("\"")
          .append(" placeholder=\"جزء من الاسم\"></div>\n");
        sb.append("<div class=\"field\"><label for=\"phone\">رقم الواتساب</label>")
          .append("<input class=\"input mono\" id=\"phone\" name=\"phone\" value=\"").append(esc(qPhone)).append("\"")
          .append(" placeholder=\"010…\" inputmode=\"numeric\"></div>\n");
        sb.append("<div class=\"field\"><label for=\"court\">المحكمة</label><select class=\"input\" id=\"court\" name=\"court\">")
          .append("<option value=\"\">كل المحاكم</option>");
        for (Map<String, Object> c : courts) {
            long id = ((Number) c.get("id")).longValue();
            sb.append("<option value=\"").append(id).append('"')
              .append(courtId != null && courtId == id ? " selected" : "")
              .append('>').append(esc(String.valueOf(c.get("name")))).append("</option>");
        }
        sb.append("</select></div>\n");
        sb.append("<div class=\"actions\">")
          .append("<button class=\"btn\" type=\"submit\">بحث</button>")
          .append("<a class=\"btn ghost\" href=\"/admin\">مسح</a>")
          .append("</div>\n");
        sb.append("</form>\n");

        String query = queryString(qName, qPhone, courtId, pageSize);
        sb.append("<div class=\"exports\">")
          .append("<a class=\"btn ghost\" href=\"/admin/export.xlsx?scope=filtered")
          .append(query.isEmpty() ? "" : "&" + esc(query)).append("\">")
          .append("تصدير النتيجة الحالية إلى Excel</a>")
          .append("<a class=\"btn ghost\" href=\"/admin/export.xlsx?scope=all\">تصدير كل الجدول إلى Excel</a>")
          .append("</div>\n");

        sb.append("<div class=\"table-wrap\">\n<table class=\"grid\">\n<thead><tr>");
        for (String column : COLUMNS) {
            sb.append("<th>").append(esc(column)).append("</th>");
        }
        sb.append("<th>أدوات</th></tr></thead>\n<tbody>\n");

        if (rows.isEmpty()) {
            sb.append("<tr><td colspan=\"8\" class=\"empty\">مفيش نتائج مطابقة.</td></tr>\n");
        }
        for (Map<String, Object> r : rows) {
            String name = str(r.get("employee_name"));
            String court = str(r.get("court_name"));
            String phone = str(r.get("phone"));
            String deviceIp = str(r.get("device_ip"));
            String deviceToken = str(r.get("device_token"));
            String tokenMark = deviceToken.isEmpty() ? ""
                    : deviceToken.substring(0, Math.min(6, deviceToken.length())) + "…";
            String gateway = str(r.get("router_gateway"));
            String createdAt = str(r.get("created_at"));
            long id = ((Number) r.get("id")).longValue();
            long rowCourtId = ((Number) r.get("court_id")).longValue();

            sb.append("<tr data-id=\"").append(id).append("\"")
              .append(" data-court-id=\"").append(rowCourtId).append("\"")
              .append(" data-court=\"").append(esc(court)).append("\"")
              .append(" data-name=\"").append(esc(name)).append("\"")
              .append(" data-phone=\"").append(esc(phone)).append("\"")
              .append(" data-device-ip=\"").append(esc(deviceIp)).append("\"")
              .append(" data-gateway=\"").append(esc(gateway)).append("\"")
              .append(" data-created=\"").append(esc(prettyWhen(createdAt))).append("\">");
            sb.append("<td class=\"num\">").append(id).append("</td>");
            String source = str(r.get("source"));
            String deviceMac = str(r.get("device_mac"));
            String adapterName = str(r.get("adapter"));
            sb.append("<td>").append(esc(court));
            if ("offline".equals(source)) {
                sb.append("<small class=\"tok src\" title=\"جاي من أداة الأوفلاين على جهاز المحكمة\">أداة</small>");
            }
            sb.append("</td>");
            sb.append("<td class=\"name\">").append(esc(name)).append("</td>");
            sb.append("<td class=\"mono\">").append(esc(phone)).append("</td>");
            sb.append("<td class=\"mono\">").append(orDash(deviceIp));
            if (!tokenMark.isEmpty()) {
                sb.append("<small class=\"tok\" title=\"معرّف المتصفح اللي سجّل (أول 6 حروف)\">tok ")
                  .append(esc(tokenMark)).append("</small>");
            }
            sb.append("</td>");
            sb.append("<td class=\"mono\">").append(orDash(gateway));
            if (!deviceMac.isEmpty()) {
                sb.append("<small class=\"tok\">").append(esc(deviceMac));
                if (!adapterName.isEmpty()) sb.append(" · ").append(esc(adapterName));
                sb.append("</small>");
            }
            sb.append("</td>");
            sb.append("<td class=\"mono when\">").append(esc(prettyWhen(createdAt))).append("</td>");
            boolean deviceReleased = !deviceIp.isEmpty() && releasedIps.contains(deviceIp);
            sb.append("<td class=\"tools\">")
              .append("<button type=\"button\" class=\"mini\" data-view>عرض</button>")
              .append(deviceIp.isEmpty() ? ""
                      : (deviceReleased
                      ? "<span class=\"pill on\" title=\"الجهاز ده مسموح له يسجّل تاني\">الجهاز مفتوح</span>"
                      : "<form method=\"post\" action=\"/admin/device\">"
                        + "<input type=\"hidden\" name=\"id\" value=\"" + id + "\">"
                        + "<input type=\"hidden\" name=\"back\" value=\"" + esc(query) + "\">"
                        + "<button class=\"mini\" type=\"submit\">فتح الجهاز</button></form>"))
              .append("<button type=\"button\" class=\"mini edit\" data-edit>تعديل</button>")
              .append("<button type=\"button\" class=\"mini danger\" data-delete>حذف</button>")
              .append("</td>");
            sb.append("</tr>\n");
        }
        sb.append("</tbody></table>\n</div>\n");

        sb.append(pager(qName, qPhone, courtId, filtered, pageNo, pageSize));

        int open = 0;
        int closed = 0;
        int hidden = 0;
        for (Map<String, Object> c : courts) {
            if (Boolean.TRUE.equals(c.get("closed"))) closed++;
            else open++;
            if (Boolean.TRUE.equals(c.get("hidden"))) hidden++;
        }
        sb.append(importBlock());
        sb.append(toolFilesBlock(toolFiles));
        sb.append("<section class=\"courts-block\">")
          .append("<h2 class=\"courts-title\">إدارة المحاكم")
          .append("<span class=\"courts-counts\">مفتوحة ").append(open)
          .append(" · مغلقة ").append(closed)
          .append(" · مخفية ").append(hidden).append("</span></h2>")
          .append("<p class=\"courts-note\">المحكمة بتفضل في قائمة التسجيل بعد ما يتسجل فيها موظف، عشان المحكمة اللي فيها أكتر من جهاز تسجّل من كل جهاز. ")
          .append("«في القائمة» معناها إنها ظاهرة للموظف في الاختيار؛ لو خفيتها مش هتظهر خالص. ")
          .append("كل حاجة في القائمة بتتعمل من هنا، والتغيير بيفضل بعد ما تقفل البرنامج وتفتحه تاني.</p>")
          .append("<div class=\"court-tools\">")
          .append("<form class=\"court-add\" method=\"post\" action=\"/admin/court\">")
          .append("<input type=\"hidden\" name=\"action\" value=\"add\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"").append(esc(query)).append("\">")
          .append("<input class=\"input\" name=\"name\" placeholder=\"اسم المحكمة الجديدة\" maxlength=\"120\" required>")
          .append("<button class=\"btn small\" type=\"submit\">إضافة محكمة</button>")
          .append("</form>")
          .append("<form class=\"court-reload\" method=\"post\" action=\"/admin/court\">")
          .append("<input type=\"hidden\" name=\"action\" value=\"reload\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"").append(esc(query)).append("\">")
          .append("<button class=\"btn ghost small\" type=\"submit\">إعادة قراءة ملف المحاكم</button>")
          .append("</form>")
          .append("<input class=\"input court-filter\" id=\"courtFilter\" placeholder=\"بحث في أسماء المحاكم\">")
          .append("</div>")
          .append("<div class=\"table-wrap\"><table class=\"grid cgrid\"><thead><tr>")
          .append("<th>م</th><th>المحكمة</th><th>التسجيل</th><th>في القائمة</th><th>المسجلين</th><th>أدوات</th>")
          .append("</tr></thead><tbody>");
        for (Map<String, Object> c : courts) {
            long cid = ((Number) c.get("id")).longValue();
            String cname = str(c.get("name"));
            boolean isClosed = Boolean.TRUE.equals(c.get("closed"));
            boolean isHidden = Boolean.TRUE.equals(c.get("hidden"));
            int count = c.get("registrations") instanceof Number ? ((Number) c.get("registrations")).intValue() : 0;
            sb.append("<tr data-court-row data-name=\"").append(esc(cname)).append("\">")
              .append("<td class=\"num\">").append(cid).append("</td>")
              .append("<td class=\"name\">").append(esc(cname)).append("</td>")
              .append("<td><span class=\"pill ").append(isClosed ? "off" : "on").append("\">")
              .append(isClosed ? "مغلقة" : "مفتوحة").append("</span></td>")
              .append("<td><span class=\"pill ").append(isHidden ? "off" : "on").append("\">")
              .append(isHidden ? "مخفية" : "ظاهرة").append("</span></td>")
              .append("<td class=\"num\">").append(count).append("</td>")
              .append("<td class=\"tools\">")
              .append(courtAction(cid, isClosed ? "open" : "close", isClosed ? "فتح التسجيل" : "غلق التسجيل", query))
              .append(courtAction(cid, isHidden ? "show" : "hide", isHidden ? "إظهار" : "إخفاء", query))
              .append("<button type=\"button\" class=\"mini edit\" data-court-rename data-id=\"").append(cid)
              .append("\" data-name=\"").append(esc(cname)).append("\">تعديل الاسم</button>")
              .append("<button type=\"button\" class=\"mini danger\" data-court-delete data-id=\"").append(cid)
              .append("\" data-name=\"").append(esc(cname)).append("\" data-records=\"").append(count)
              .append("\">حذف</button>")
              .append("</td></tr>");
        }
        sb.append("</tbody></table></div></section>\n");
        sb.append("</section>\n");
        sb.append(footer(year));
        sb.append("</main>\n");

        // ---- view modal
        sb.append("<div class=\"modal\" id=\"viewModal\" hidden>\n")
          .append("<div class=\"modal-card\">\n")
          .append("<h2>تفاصيل التسجيل</h2>\n")
          .append("<dl class=\"details\" id=\"viewBody\"></dl>\n")
          .append("<div class=\"modal-actions\"><button class=\"btn\" type=\"button\" data-close>إغلاق</button></div>\n")
          .append("</div>\n</div>\n");

        // ---- edit modal
        sb.append("<div class=\"modal\" id=\"editModal\" hidden>\n<div class=\"modal-card\">\n")
          .append("<h2>تعديل بيانات التسجيل</h2>\n")
          .append("<form method=\"post\" action=\"/admin/update\" id=\"editForm\" autocomplete=\"off\">\n")
          .append("<input type=\"hidden\" name=\"id\" id=\"editId\">\n")
          .append("<input type=\"hidden\" name=\"back\" value=\"").append(esc(query)).append("\">\n")
          .append("<div class=\"field block\"><label for=\"editCourt\">المحكمة</label><select class=\"input\" id=\"editCourt\" name=\"court\">");
        for (Map<String, Object> c : courts) {
            long id = ((Number) c.get("id")).longValue();
            sb.append("<option value=\"").append(id).append("\">")
              .append(esc(String.valueOf(c.get("name")))).append("</option>");
        }
        sb.append("</select></div>\n")
          .append("<div class=\"field block\"><label for=\"editName\">اسم الموظف</label>")
          .append("<input class=\"input\" id=\"editName\" name=\"name\" maxlength=\"80\" required></div>\n")
          .append("<div class=\"field block\"><label for=\"editPhone\">رقم الواتساب</label>")
          .append("<input class=\"input mono\" id=\"editPhone\" name=\"phone\" inputmode=\"numeric\" maxlength=\"20\" required></div>\n")
          .append("<div class=\"modal-actions\">")
          .append("<button class=\"btn\" type=\"submit\">حفظ التعديل</button>")
          .append("<button class=\"btn ghost\" type=\"button\" data-close>إلغاء</button>")
          .append("</div>\n</form>\n</div>\n</div>\n");

        sb.append("<form method=\"post\" action=\"/admin/delete\" id=\"deleteForm\" hidden>")
          .append("<input type=\"hidden\" name=\"id\" id=\"deleteId\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"").append(esc(query)).append("\">")
          .append("</form>\n");

        // ---- court rename modal and the hidden form a court delete submits
        sb.append("<div class=\"modal\" id=\"courtModal\" hidden>\n<div class=\"modal-card\">\n")
          .append("<h2>تعديل اسم المحكمة</h2>\n")
          .append("<form method=\"post\" action=\"/admin/court\" id=\"courtForm\" autocomplete=\"off\">\n")
          .append("<input type=\"hidden\" name=\"id\" id=\"courtId\">\n")
          .append("<input type=\"hidden\" name=\"action\" value=\"rename\">\n")
          .append("<input type=\"hidden\" name=\"back\" value=\"").append(esc(query)).append("\">\n")
          .append("<div class=\"field block\"><label for=\"courtName\">اسم المحكمة</label>")
          .append("<input class=\"input\" id=\"courtName\" name=\"name\" maxlength=\"120\" required></div>\n")
          .append("<p class=\"modal-hint\">التسجيلات القديمة بتحتفظ باسم المحكمة وقت التسجيل، فالتعديل مش بيغيّر السجل القديم.</p>\n")
          .append("<div class=\"modal-actions\">")
          .append("<button class=\"btn\" type=\"submit\">حفظ الاسم</button>")
          .append("<button class=\"btn ghost\" type=\"button\" data-close>إلغاء</button>")
          .append("</div>\n</form>\n</div>\n</div>\n");

        sb.append("<form method=\"post\" action=\"/admin/court\" id=\"courtDeleteForm\" hidden>")
          .append("<input type=\"hidden\" name=\"id\" id=\"courtDeleteId\">")
          .append("<input type=\"hidden\" name=\"action\" value=\"delete\">")
          .append("<input type=\"hidden\" name=\"back\" value=\"").append(esc(query)).append("\">")
          .append("</form>\n");

        sb.append(script(message));
        sb.append("</body>\n</html>\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------ parts

    /**
     * The result of the action, written into the page itself. It arrives with the redirect, so it
     * is there after the reload, at the top, in Arabic, without a toast that can be missed.
     */
    private static String flash(String message) {
        if (message == null || message.isEmpty()) return "";
        String text;
        boolean ok;
        if (message.startsWith("gateway_filled")) {
            String n = message.split("\\.").length > 1 ? message.split("\\.")[1] : "0";
            return "<div class=\"flash ok\" role=\"status\"><span class=\"flash-text\">"
                    + esc("تمت تعبئة بوابة الشبكة في " + n + " تسجيل كان فاضي.")
                    + "</span><button class=\"flash-x\" type=\"button\" aria-label=\"إغلاق\" "
                    + "onclick=\"this.parentNode.remove()\">&times;</button></div>\n";
        }
        if (message.startsWith("court_reloaded")) {
            String[] parts = message.split("\\.");
            String added = parts.length > 1 ? parts[1] : "0";
            String removed = parts.length > 2 ? parts[2] : "0";
            String held = parts.length > 3 ? parts[3] : "0";
            text = "تمت قراءة ملف المحاكم: أضيفت " + added + " محكمة، واتشالت " + removed + ".";
            if (!"0".equals(held)) {
                text += " ومحاكم ليها تسجيلات اتقفلت واتخفت بدل ما تتشال: " + held + ".";
            }
            if (!lastCourtsFile.isEmpty()) text += " الملف: " + lastCourtsFile;
            ok = true;
        } else {
            switch (message) {
                case "court_opened": text = "تم فتح المحكمة للتسجيل."; ok = true; break;
                case "court_closed": text = "تم غلق المحكمة: مش هتظهر في قائمة التسجيل."; ok = true; break;
                case "court_hidden": text = "تم إخفاء المحكمة من قائمة التسجيل."; ok = true; break;
                case "court_shown": text = "المحكمة رجعت تظهر في قائمة التسجيل."; ok = true; break;
                case "court_added": text = "تمت إضافة المحكمة."; ok = true; break;
                case "court_renamed": text = "تم تعديل اسم المحكمة. التسجيلات القديمة بتحتفظ بالاسم القديم."; ok = true; break;
                case "court_deleted": text = "تم حذف المحكمة من القائمة."; ok = true; break;
                case "deleted": text = "تم حذف التسجيل."; ok = true; break;
                case "no_tool_files": text = "لسه مفيش ملفات من الأداة وصلت، فمفيش حاجة تتحمل."; ok = false; break;
                case "updated": text = "تم حفظ التعديل."; ok = true; break;
                case "device_released": text = "تم فتح الجهاز: يقدر يسجّل منه تاني، والحجب بيرجع بعد ما يسجّل."; ok = true; break;
                case "update_mode_on": text = "وضع التحديث اتفتح: الأجهزة اللي سجّلت هتشوف الفورم متعبّي ببياناتها."; ok = true; break;
                case "update_mode_off": text = "وضع التحديث اتقفل: الأجهزة اللي سجّلت هتشوف كارت «تم تسجيل محكمتك بالفعل»."; ok = true; break;
                case "court_has_records":
                    text = "مش هينفع تحذف المحكمة دي: فيها تسجيلات مسجّلة بالفعل. "
                            + "لو مش عايزها تظهر للموظفين، استخدم «إخفاء» أو «غلق التسجيل» بدل الحذف.";
                    ok = false; break;
                case "court_exists": text = "في محكمة تانية بنفس الاسم بالفعل. اختار اسم مختلف."; ok = false; break;
                case "court_noname": text = "اكتب اسم المحكمة الأول."; ok = false; break;
                case "court_reload_failed": text = "تعذرت قراءة ملف المحاكم، راجع الملف وحاول تاني."; ok = false; break;
                case "device_norelease": text = "التسجيل ده مفيهوش آي بي جهاز، فمفيش جهاز يتفتح."; ok = false; break;
                case "gateway_saved": text = "تم حفظ بوابة الشبكة: التسجيلات الجديدة هتاخد القيمة دي."; ok = true; break;
                case "gateway_auto": text = "بوابة الشبكة رجعت للكشف التلقائي."; ok = true; break;
                case "gateway_invalid": text = "العنوان مش صحيح. اكتبه بالشكل 192.168.1.1."; ok = false; break;
                case "notfound": text = "الحاجة اللي طلبتها مش موجودة. حدّث الصفحة وحاول تاني."; ok = false; break;
                case "invalid": text = "البيانات مش صحيحة، راجع الاسم والرقم."; ok = false; break;
                case "dup_name": text = "الاسم مسجّل بالفعل لموظف تاني."; ok = false; break;
                case "dup_phone": text = "رقم الواتساب مسجّل بالفعل."; ok = false; break;
                default: text = message; ok = true; break;
            }
        }
        return "<div class=\"flash " + (ok ? "ok" : "warn") + "\" role=\"status\">"
                + "<span class=\"flash-text\">" + esc(text) + "</span>"
                + "<button class=\"flash-x\" type=\"button\" aria-label=\"إغلاق\" "
                + "onclick=\"this.parentNode.remove()\">&times;</button></div>\n";
    }

    /** One number at the top of the admin page. */
    private static String scard(String label, String value) {
        return "<div class=\"scard\"><span class=\"slabel\">" + esc(label)
                + "</span><span class=\"svalue\">" + value + "</span></div>";
    }

    /** One court-state button: a tiny form that posts the action and comes back to this view. */
    private static String courtAction(long id, String action, String label, String back) {
        return "<form method=\"post\" action=\"/admin/court\">"
                + "<input type=\"hidden\" name=\"id\" value=\"" + id + "\">"
                + "<input type=\"hidden\" name=\"action\" value=\"" + action + "\">"
                + "<input type=\"hidden\" name=\"back\" value=\"" + esc(back) + "\">"
                + "<button class=\"mini" + ("close".equals(action) ? " danger" : "") + "\" type=\"submit\">"
                + esc(label) + "</button></form>";
    }

    private static String pager(String qName, String qPhone, Long courtId, int filtered, int pageNo, int pageSize) {
        int pages = Math.max(1, (int) Math.ceil(filtered / (double) pageSize));
        String qs = queryString(qName, qPhone, courtId, pageSize);
        String base = "/admin?" + (qs.isEmpty() ? "" : qs + "&");
        StringBuilder sb = new StringBuilder("<div class=\"pager\">");
        sb.append(step(base, 1, "الأول", pageNo > 1));
        sb.append(step(base, pageNo - 1, "السابق", pageNo > 1));
        sb.append("<span class=\"pageno\">صفحة ").append(pageNo).append(" من ").append(pages).append("</span>");
        sb.append(step(base, pageNo + 1, "التالي", pageNo < pages));
        sb.append(step(base, pages, "الأخير", pageNo < pages));
        sb.append("<form class=\"size-form\" method=\"get\" action=\"/admin\">");
        if (qName != null && !qName.isBlank()) sb.append("<input type=\"hidden\" name=\"q\" value=\"").append(esc(qName)).append("\">");
        if (qPhone != null && !qPhone.isBlank()) sb.append("<input type=\"hidden\" name=\"phone\" value=\"").append(esc(qPhone)).append("\">");
        if (courtId != null) sb.append("<input type=\"hidden\" name=\"court\" value=\"").append(courtId).append("\">");
        sb.append("<label for=\"size\">عدد الصفوف</label>");
        sb.append("<select id=\"size\" name=\"size\" onchange=\"this.form.submit()\">");
        for (int option : new int[]{25, 50}) {
            sb.append("<option value=\"").append(option).append('"')
              .append(option == pageSize ? " selected" : "").append('>').append(option).append("</option>");
        }
        sb.append("</select></form>");
        sb.append("</div>");
        return sb.toString();
    }

    private static String step(String base, int page, String label, boolean enabled) {
        if (!enabled) {
            return "<span class=\"btn ghost off\">" + label + "</span>";
        }
        return "<a class=\"btn ghost\" href=\"" + esc(base + "page=" + page) + "\">" + label + "</a>";
    }

    private static String queryString(String qName, String qPhone, Long courtId, int pageSize) {
        StringBuilder sb = new StringBuilder();
        if (qName != null && !qName.isBlank()) sb.append("q=").append(url(qName)).append('&');
        if (qPhone != null && !qPhone.isBlank()) sb.append("phone=").append(url(qPhone)).append('&');
        if (courtId != null) sb.append("court=").append(courtId).append('&');
        if (pageSize > 0) sb.append("size=").append(pageSize).append('&');
        if (sb.length() > 0) sb.setLength(sb.length() - 1);
        return sb.toString();
    }

    private static String footer(int year) {
        return "<footer class=\"foot\">\n"
                + "<div class=\"who\">جمهورية مصر العربية — وزارة العدل — قطاع التفتيش القضائي</div>\n"
                + "<div>جميع الحقوق محفوظة © وزارة العدل " + year + "</div>\n"
                + "</footer>\n";
    }

    private static String head(String title) {
        return "<!doctype html>\n<html lang=\"ar\" dir=\"rtl\">\n<head>\n"
                + "<meta charset=\"utf-8\">\n"
                + "<meta name=\"viewport\" content=\"width=device-width, initial-scale=1\">\n"
                + "<meta name=\"robots\" content=\"noindex\">\n"
                + "<meta name=\"theme-color\" content=\"#AD8D42\">\n"
                + "<title>" + esc(title) + "</title>\n"
                + "<link rel=\"icon\" type=\"image/png\" href=\"/assets/emblem.png\">\n"
                + "<link rel=\"shortcut icon\" href=\"/assets/favicon.ico\">\n"
                + "<link rel=\"preload\" as=\"font\" type=\"font/woff\" href=\"/assets/jf-flat.woff\" crossorigin>\n"
                + "<link rel=\"stylesheet\" href=\"/assets/notie.css\">\n"
                + "<link rel=\"stylesheet\" href=\"/assets/support.css\">\n"
                + "<script src=\"/assets/support.js\" defer></script>\n"
                + "<style>" + css() + "</style>\n</head>\n";
    }

    private static String css() {
        return ""
            + "@font-face{font-family:\"JF Flat\";src:url(\"/assets/jf-flat.woff\") format(\"woff\");"
            + "font-weight:normal;font-style:normal;font-display:swap}"
            + ":root{--gold:#AD8D42;--gold-dark:#8C7133;--gold-light:#D6BF88;--olive:#4C5717;"
            + "--cream:#F7F4EC;--cream-line:#E6DCC4;--ink:#000;--body:#333;--muted:#6B6B6B;--brick:#8B2500}"
            + "*{box-sizing:border-box}"
            + "html,body{margin:0;padding:0}"
            + "body{background:#fff;color:var(--body);font-family:\"JF Flat\",\"Segoe UI\",Tahoma,Arial,sans-serif;"
            + "font-size:16px;line-height:1.7;-webkit-text-size-adjust:100%}"
            + ".band{position:fixed;top:0;right:0;left:0;height:29vh;min-height:180px;background:var(--gold);"
            + "border-bottom:4px solid var(--gold-dark);z-index:1}"
            + ".page{position:relative;z-index:2;padding:52px 16px 28px;max-width:1500px;margin:0 auto}"
            + ".card{background:#fff;border-radius:16px;border-top:5px solid var(--ink);"
            + "border-bottom:5px solid var(--gold);box-shadow:3px 3px 4px rgba(34,34,34,.25);padding:26px 26px 18px}"
            + ".card.narrow{max-width:430px;margin:6vh auto 0;text-align:center;padding:30px 30px 22px}"
            + ".card.wide{max-width:1420px;margin:0 auto}"
            + ".emblem{width:104px;height:104px;display:block;margin:0 auto 8px}"
            + ".emblem.small{width:64px;height:64px;margin:0}"
            + ".org{font-size:14px;font-weight:700;color:var(--olive)}"
            + ".sector{font-size:13px;font-weight:700;color:var(--gold-dark);margin-top:2px}"
            + "h1{font-family:\"JF Flat\",\"Segoe UI\",Tahoma,sans-serif;font-size:24px;font-weight:700;"
            + "margin:8px 0 0;color:var(--ink)}"
            + ".rule{height:3px;background:var(--gold);border-radius:2px;margin:14px 0 18px}"
            + ".label{display:block;text-align:right;font-size:14px;font-weight:700;color:var(--olive);margin:0 0 6px}"
            + ".input{width:100%;padding:11px 13px;font-family:inherit;font-size:16px;color:var(--body);"
            + "background:var(--cream);border:1px solid var(--cream-line);border-radius:10px;outline:none}"
            + ".input:focus{border-color:var(--gold);background:#fff;box-shadow:0 0 0 3px rgba(173,141,66,.15)}"
            + ".btn{display:inline-block;width:100%;padding:12px 18px;font-family:inherit;font-size:16px;font-weight:700;"
            + "color:#fff;background:var(--gold);border:0;border-radius:10px;cursor:pointer;text-decoration:none;text-align:center}"
            + ".btn:hover{background:var(--gold-dark)}"
            + ".btn.ghost{background:#fff;color:var(--olive);border:1px solid var(--cream-line)}"
            + ".btn.ghost:hover{background:var(--cream)}"
            + ".error{margin:10px 0 0;padding:9px 12px;border-radius:10px;background:#FBEDE7;color:var(--brick);"
            + "font-size:14px;font-weight:700}"
            + ".login-form .btn{margin-top:24px}"
            + ".muted{color:var(--muted)}"
            + ".mono{font-family:\"Consolas\",\"Courier New\",monospace;direction:ltr;unicode-bidi:embed;font-size:13px}"
            + ".head-row{display:flex;align-items:center;gap:14px}"
            + ".head-text{flex:1}"
            + ".head-text h1{font-size:21px;margin:4px 0 0}"
            + ".logout{width:auto}"
            + ".logout .btn{width:auto;padding:8px 18px;font-size:14px}"
            + ".stats{display:flex;gap:18px;flex-wrap:wrap;font-size:14px;color:var(--olive);font-weight:700;margin:0 0 12px}"
            + ".stats b{color:var(--ink)}"
            + ".filters{display:flex;gap:12px;flex-wrap:wrap;align-items:flex-end;margin:0 0 10px;"
            + "background:var(--cream);border:1px solid var(--cream-line);border-radius:12px;padding:12px}"
            + ".filters .field{flex:1;min-width:170px}"
            + ".filters .field label{display:block;font-size:13px;font-weight:700;color:var(--olive);margin:0 0 4px}"
            + ".filters .actions{display:flex;gap:8px;width:auto}"
            + ".filters .actions .btn{width:auto;padding:11px 20px}"
            + ".exports{display:flex;gap:10px;flex-wrap:wrap;margin:0 0 14px}"
            + ".exports .btn{width:auto;flex:0 0 auto;white-space:nowrap;padding:9px 16px;font-size:14px}"
            + ".table-wrap{overflow-x:auto;border:1px solid var(--cream-line);border-radius:12px}"
            + "table.grid{width:100%;border-collapse:collapse;font-size:14px;min-width:880px}"
            + "table.grid th{background:var(--cream);color:var(--olive);font-weight:700;font-size:13px;"
            + "padding:10px 8px;border-bottom:2px solid var(--gold-light);white-space:nowrap;text-align:right}"
            + "table.grid td{padding:9px 8px;border-bottom:1px solid var(--cream-line);vertical-align:middle}"
            + "table.grid tr:last-child td{border-bottom:0}"
            + "table.grid tbody tr:hover{background:#FCFAF4}"
            + "table.grid td.num{color:var(--muted);width:52px}"
            + "table.grid td.name{font-weight:700;color:var(--ink);min-width:150px}"
            + "table.grid td.when{white-space:nowrap;color:var(--muted)}"
            + "table.grid td.tools{white-space:nowrap}"
            + "table.grid td.empty{text-align:center;color:var(--muted);padding:26px}"
            + ".mini{padding:5px 10px;margin-left:5px;font-family:inherit;font-size:12.5px;font-weight:700;"
            + "border-radius:8px;border:1px solid var(--cream-line);background:#fff;color:var(--olive);cursor:pointer}"
            + ".mini:hover{background:var(--cream)}"
            + ".mini.edit{border-color:var(--gold-light);color:var(--gold-dark)}"
            + ".mini.danger{border-color:#E7C6B8;color:var(--brick)}"
            + ".mini.danger:hover{background:#FBEDE7}"
            + ".pager{display:flex;gap:12px;align-items:center;justify-content:center;margin:14px 0 0}"
            + ".pager .btn{width:auto;padding:8px 18px;font-size:14px}"
            + ".pageno{font-size:13px;color:var(--muted)}"
            + ".pager .btn.off{opacity:.45;cursor:default;pointer-events:none}"
            + ".size-form{display:flex;align-items:center;gap:6px;margin:0 0 0 8px;font-size:13px;color:var(--muted)}"
            + ".courts-block{margin:20px 0 0;border-top:1px solid var(--cream-line);padding-top:14px}"
            + ".courts-title{font-size:16px;margin:0 0 8px;color:var(--ink);display:flex;gap:10px;align-items:center;flex-wrap:wrap}"
            + ".courts-counts{font-size:13px;font-weight:700;color:var(--olive);background:var(--cream);"
            + "border:1px solid var(--cream-line);border-radius:20px;padding:2px 12px}"
            + ".courts-note{margin:0 0 12px;font-size:12.5px;color:var(--muted);line-height:1.8}"
            + ".gwbox{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin:0 0 12px;"
            + "padding:9px 14px;border-radius:12px;border:1px solid var(--cream-line);background:var(--cream)}"
            + ".gwbox form{display:flex;gap:6px;margin:0}"
            + ".gwbox .input{width:150px;padding:7px 10px;font-size:14px}"
            + ".flash{display:flex;align-items:flex-start;gap:10px;margin:0 0 12px;padding:11px 14px;"
            + "border-radius:12px;font-size:14.5px;font-weight:700;line-height:1.8;border:1px solid}"
            + ".flash.ok{background:#F2F5E6;border-color:#CBD3A8;color:var(--olive)}"
            + ".flash.warn{background:#F9EEE9;border-color:#E4C3B6;color:var(--brick)}"
            + ".flash-text{flex:1}"
            + ".flash-x{border:0;background:transparent;color:inherit;font-size:20px;line-height:1;"
            + "cursor:pointer;font-family:inherit;padding:0 2px}"
            + ".updmode{display:flex;align-items:center;gap:10px;flex-wrap:wrap;margin:0 0 12px;"
            + "padding:9px 14px;border-radius:12px;border:1px solid var(--cream-line);background:var(--cream)}"
            + ".updmode.on{background:#F2F5E6;border-color:#CBD3A8}"
            + ".updlabel{font-size:13.5px;font-weight:700;color:var(--ink)}"
            + ".updnote{font-size:12.5px;color:var(--muted);flex:1 1 320px}"
            + ".tok{display:block;font-size:10.5px;color:var(--muted);direction:ltr;text-align:left;margin-top:2px}"
            + ".tok.src{color:var(--gold);font-weight:600}"
            + ".import-block{margin:0 0 14px;padding:14px 16px;border:1px solid var(--line);border-radius:14px;background:var(--cream)}"
            + ".import-form{display:flex;gap:8px;align-items:center;flex-wrap:wrap;margin:0 0 8px}"
            + ".import-form input[type=file]{flex:1 1 320px}"
            + ".updmode form{margin:0}"
            + ".summary{display:grid;grid-template-columns:repeat(auto-fit,minmax(170px,1fr));gap:10px;margin:0 0 12px}"
            + ".scard{background:var(--cream);border:1px solid var(--cream-line);border-radius:12px;padding:9px 14px;"
            + "display:flex;flex-direction:column;gap:2px}"
            + ".slabel{font-size:12.5px;color:var(--muted);font-weight:700}"
            + ".svalue{font-size:22px;font-weight:700;color:var(--olive);line-height:1.3}"
            + ".svalue small{font-size:13px;font-weight:700;color:var(--muted)}"
            + ".court-tools{display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin:0 0 10px}"
            + ".court-tools form{display:flex;gap:6px;margin:0}"
            + ".court-add{flex:1 1 340px}"
            + ".court-add .input{flex:1}"
            + ".court-filter{max-width:220px;flex:0 1 220px}"
            + ".btn.small{padding:8px 14px;font-size:13px;width:auto}"
            + ".cgrid td{vertical-align:middle}"
            + ".cgrid .tools{display:flex;gap:4px;flex-wrap:wrap}"
            + ".cgrid .tools form{display:inline;margin:0}"
            + ".pill{display:inline-block;font-size:12px;font-weight:700;border-radius:20px;padding:1px 10px;"
            + "border:1px solid var(--cream-line);white-space:nowrap}"
            + ".pill.on{color:var(--olive);background:#F2F5E6;border-color:#CBD3A8}"
            + ".pill.off{color:var(--brick);background:#F9EEE9;border-color:#E4C3B6}"
            + ".modal-hint{margin:0 0 12px;font-size:12.5px;color:var(--muted);line-height:1.7}"
            + ".court-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(190px,1fr));gap:8px}"
            + ".court-chip{border:1px solid var(--cream-line);border-radius:10px;padding:8px 10px;"
            + "display:flex;flex-direction:column;gap:2px;background:#fff}"
            + ".court-chip.closed{background:var(--cream);border-color:var(--gold-light)}"
            + ".cname{font-weight:700;font-size:13.5px;color:var(--ink)}"
            + ".cstate{font-size:12px;color:var(--muted)}"
            + ".court-chip .mini{margin:6px 0 0;width:100%}"
            + ".size-form select{padding:6px 8px;font-family:inherit;font-size:13px;color:var(--olive);"
            + "background:#fff;border:1px solid var(--cream-line);border-radius:8px}"
            + ".foot{margin-top:18px;text-align:center;color:var(--muted);font-size:12.5px;line-height:1.7}"
            + ".foot .who{color:var(--olive);font-weight:700}"
            + ".modal{position:fixed;inset:0;z-index:60;background:rgba(0,0,0,.45);display:flex;"
            + "align-items:center;justify-content:center;padding:18px}"
            + ".modal[hidden]{display:none}"
            + ".modal-card{background:#fff;border-radius:16px;border-top:5px solid var(--ink);"
            + "border-bottom:5px solid var(--gold);box-shadow:3px 3px 6px rgba(0,0,0,.3);padding:22px 24px;"
            + "width:100%;max-width:520px;max-height:88vh;overflow:auto}"
            + ".modal-card h2{font-size:19px;margin:0 0 14px;color:var(--ink)}"
            + ".details{display:grid;grid-template-columns:1fr 1fr;gap:8px 14px;margin:0 0 16px}"
            + ".details dt{font-size:12.5px;color:var(--muted);font-weight:700}"
            + ".details dd{margin:0 0 8px;font-size:14px;color:var(--ink);word-break:break-word}"
            + ".modal-actions{display:flex;gap:10px;justify-content:flex-start;margin-top:6px}"
            + ".modal-actions .btn{width:auto;padding:10px 22px}"
            + ".field.block{margin:0 0 12px}"
            + "@media (max-width:700px){.page{padding:34px 10px 22px}.card{padding:18px 14px 14px}"
            + ".head-row{flex-wrap:wrap}.head-text h1{font-size:18px}.filters .field{min-width:100%}}";
    }

    private static String script(String message) {
        return "<script src=\"/assets/notie.js\"></script>\n<script>\n(function(){\n"
            + "var viewModal=document.getElementById('viewModal'),editModal=document.getElementById('editModal');\n"
            + "var courtModal=document.getElementById('courtModal'),courtForm=document.getElementById('courtForm');\n"
            + "var courtDeleteForm=document.getElementById('courtDeleteForm');\n"
            + "var editForm=document.getElementById('editForm'),deleteForm=document.getElementById('deleteForm');\n"
            + "function open(m){m.hidden=false}\n"
            + "function close(){viewModal.hidden=true;editModal.hidden=true;courtModal.hidden=true}\n"
            + "document.querySelectorAll('[data-close]').forEach(function(b){b.addEventListener('click',close)});\n"
            + "[viewModal,editModal,courtModal].forEach(function(m){m.addEventListener('click',function(e){if(e.target===m)close()})});\n"
            + "document.addEventListener('keydown',function(e){if(e.key==='Escape')close()});\n"
            + "var LABELS=[['المحكمة','court'],['اسم الموظف','name'],['رقم الواتساب','phone'],['عنوان IP الجهاز','deviceIp'],"
            + "['بوابة الشبكة','gateway'],['وقت التسجيل','created']];\n"
            + "document.querySelectorAll('[data-view]').forEach(function(b){b.addEventListener('click',function(){\n"
            + "  var tr=b.closest('tr'),body=document.getElementById('viewBody');body.innerHTML='';\n"
            + "  LABELS.forEach(function(p){\n"
            + "    var v=tr.getAttribute('data-'+p[1].replace(/[A-Z]/g,function(c){return '-'+c.toLowerCase()}))||'—';\n"
            + "    var dt=document.createElement('dt');dt.textContent=p[0];\n"
            + "    var dd=document.createElement('dd');dd.textContent=v;\n"
            + "    if(['phone','deviceIp','gateway','created'].indexOf(p[1])>=0)dd.className='mono';\n"
            + "    body.appendChild(dt);body.appendChild(dd);\n"
            + "  });\n"
            + "  open(viewModal);\n"
            + "})});\n"
            + "document.querySelectorAll('[data-edit]').forEach(function(b){b.addEventListener('click',function(){\n"
            + "  var tr=b.closest('tr');\n"
            + "  document.getElementById('editId').value=tr.getAttribute('data-id');\n"
            + "  document.getElementById('editCourt').value=tr.getAttribute('data-court-id');\n"
            + "  document.getElementById('editName').value=tr.getAttribute('data-name');\n"
            + "  document.getElementById('editPhone').value=tr.getAttribute('data-phone');\n"
            + "  open(editModal);\n"
            + "})});\n"
            + "document.querySelectorAll('[data-delete]').forEach(function(b){b.addEventListener('click',function(){\n"
            + "  var tr=b.closest('tr'),id=tr.getAttribute('data-id'),name=tr.getAttribute('data-name');\n"
            + "  var ask='حذف تسجيل «'+name+'» نهائيًا؟ مش هينفع نرجّعه.';\n"
            + "  function go(){document.getElementById('deleteId').value=id;deleteForm.submit();}\n"
            + "  if(window.notie&&notie.confirm){notie.confirm({text:ask,submitText:'حذف',cancelText:'إلغاء',submit:go,cancel:function(){}});}\n"
            + "  else if(confirm(ask)){go();}\n"
            + "})});\n"
            + "document.querySelectorAll('[data-court-rename]').forEach(function(b){b.addEventListener('click',function(){\n"
            + "  document.getElementById('courtId').value=b.getAttribute('data-id');\n"
            + "  document.getElementById('courtName').value=b.getAttribute('data-name');\n"
            + "  open(courtModal);\n"
            + "})});\n"
            + "document.querySelectorAll('[data-court-delete]').forEach(function(b){b.addEventListener('click',function(){\n"
            + "  var id=b.getAttribute('data-id'),name=b.getAttribute('data-name'),n=b.getAttribute('data-records');\n"
            + "  var ask=n&&n!=='0'?'حذف محكمة «'+name+'»؟ فيها '+n+' تسجيل، فالحذف مش هينفع قبل ما التسجيلات تتشال.'"
            + ":'حذف محكمة «'+name+'» نهائيًا من القائمة؟';\n"
            + "  function go(){document.getElementById('courtDeleteId').value=id;courtDeleteForm.submit();}\n"
            + "  if(window.notie&&notie.confirm){\n"
            + "    notie.confirm({text:ask,submitText:'حذف',cancelText:'إلغاء',submit:go,cancel:function(){}});\n"
            + "    setTimeout(function(){\n"
            + "      var btns=document.querySelectorAll('.notie-background .notie-button');\n"
            + "      if(btns.length){btns[0].onclick=function(){go();};}\n"
            + "    },0);\n"
            + "  } else if(confirm(ask)){go();}\n"
            + "})});\n"
            + "var cf=document.getElementById('courtFilter');\n"
            + "if(cf){cf.addEventListener('input',function(){\n"
            + "  var v=cf.value.trim();\n"
            + "  document.querySelectorAll('[data-court-row]').forEach(function(tr){\n"
            + "    tr.hidden=v!==''&&tr.getAttribute('data-name').indexOf(v)<0;\n"
            + "  });\n"
            + "})};\n"
            + "var msg=" + jsString(message) + ";\n"
            + "if(msg){window.scrollTo(0,0);}\n"
            + "if(false&&msg&&window.notie&&notie.alert){\n"
            + "  var m={updated:['تم حفظ التعديل.',1],deleted:['تم حذف التسجيل.',1],court_opened:['تم فتح المحكمة للتسجيل.',1],"
            + "court_closed:['تم غلق المحكمة.',1],court_hidden:['تم إخفاء المحكمة من قائمة التسجيل.',1],"
            + "court_shown:['المحكمة رجعت تظهر في قائمة التسجيل.',1],court_added:['تمت إضافة المحكمة.',1],"
            + "court_renamed:['تم تعديل اسم المحكمة.',1],court_deleted:['تم حذف المحكمة من القائمة.',1],"
            + "court_exists:['في محكمة تانية بنفس الاسم بالفعل.',3],"
            + "court_has_records:['المحكمة فيها تسجيلات، فمش هينفع تتحذف. اقفلها أو أخفيها بدل الحذف.',3],"
            + "court_noname:['اكتب اسم المحكمة الأول.',3],"
            + "court_reload_failed:['تعذرت قراءة ملف المحاكم، راجع الملف وحاول تاني.',3],"
            + "device_released:['تم فتح الجهاز، يقدر يسجّل منه تاني.',1],"
            + "device_norelease:['التسجيل ده مفيهوش آي بي جهاز، فمفيش جهاز يتفتح.',3],"
            + "update_mode_on:['وضع التحديث اتفتح: الأجهزة اللي سجّلت هتشوف الفورم متعبّي ببياناتها.',1],"
            + "update_mode_off:['وضع التحديث اتقفل: الأجهزة اللي سجّلت هتشوف كارت «تم تسجيل محكمتك بالفعل».',1],"
            + "invalid:['البيانات مش صحيحة، راجع الاسم والرقم.',3],"
            + "dup_name:['الاسم مسجّل بالفعل لموظف تاني.',3],dup_phone:['رقم الواتساب مسجّل بالفعل.',3],notfound:['التسجيل مش موجود، حدّث الصفحة.',3]};\n"
            + "  if(msg.indexOf('court_reloaded')===0){\n"
            + "    var p=msg.split('.'),t='تمت قراءة ملف المحاكم: أضيفت '+p[1]+' واتشالت '+p[2]+'.';\n"
            + "    if(p[3]&&p[3]!=='0')t+=' ومحاكم ليها تسجيلات اتقفلت واتخفت بدل ما تتشال: '+p[3]+'.';\n"
            + "    notie.alert({type:1,text:t,time:6});\n"
            + "  } else { var v=m[msg];if(v){notie.alert({type:v[1],text:v[0],time:4});} }\n"
            + "}\n"
            + "})();\n</script>\n";
    }

    /** The box where the files that came back from the courts are dropped in. */
    static String importBlock() {
        StringBuilder sb = new StringBuilder();
        sb.append("<section class=\"import-block\" id=\"import\">")
          .append("<h2 class=\"courts-title\">استيراد ملفات الأداة (الأوفلاين)</h2>")
          .append("<p class=\"courts-note\">الملفات اللي بتبعتها المحاكم على واتساب. اختار كل الملفات مرة واحدة، ")
          .append("أو اختار الفولدر كله، أو اسحبهم بالماوس على المربع تحت. البرنامج يضيفهم تسجيلات ويقول كل ملف ")
          .append("اتحفظ ولا اترفض وليه. نفس الملف لو وصل مرتين بيتحسب مرة واحدة. ")
          .append("لو الجهة مش في قائمة المحاكم، البرنامج بيضيفها لوحده.</p>")
          .append("<form method=\"post\" action=\"/admin/import\" enctype=\"multipart/form-data\" ")
          .append("class=\"import-form\" style=\"display:block\">")
          .append("<div id=\"dropZone\" style=\"width:100%;box-sizing:border-box;border:2px dashed #E6DCC4;border-radius:10px;padding:18px;text-align:center;")
          .append("background:#FBF9F2;cursor:pointer;color:#4C5717;font-size:14px\">")
          .append("اسحب ملفات الواتساب (أو الفولدر) هنا، أو اضغط هنا للاختيار")
          .append("<div id=\"dropHint\" style=\"font-size:12px;color:#7a7466;margin-top:6px\">ملفات .txt اللي الأداة بتعملها</div>")
          .append("</div>")
          .append("<div style=\"display:flex;gap:8px;flex-wrap:wrap;align-items:center;margin-top:10px\">")
          .append("<label class=\"btn ghost small\" style=\"cursor:pointer;margin:0\">اختار ملفات")
          .append("<input id=\"fileInput\" type=\"file\" name=\"files\" multiple accept=\".txt,text/plain\" style=\"display:none\">")
          .append("</label>")
          .append("<label class=\"btn ghost small\" style=\"cursor:pointer;margin:0\">اختار فولدر كامل")
          .append("<input id=\"dirInput\" type=\"file\" name=\"files\" webkitdirectory directory multiple style=\"display:none\">")
          .append("</label>")
          .append("<button class=\"btn small\" type=\"submit\" style=\"padding:11px 26px;font-size:14px\">استيراد الملفات</button>")
          .append("</div>")
          .append("</form>")
          .append("<form method=\"get\" action=\"/admin/export-imported\" class=\"import-form\">")
          .append("<button class=\"btn ghost\" type=\"submit\">تصدير كل المستورد إلى Excel (شيت واحد)</button>")
          .append("</form>")
          .append(importDropScript())
          .append("</section>\n");
        return sb.toString();
    }

    /**
     * Drag and drop: the admin can pull a whole WhatsApp folder onto the box instead of picking
     * files one by one. The dropped .txt files are put into the form's own input, so the ordinary
     * submit button still sends them and nothing is imported by accident.
     */
    private static String importDropScript() {
        return "<script>\n(function(){\n"
                + "  var zone=document.getElementById('dropZone'),input=document.getElementById('fileInput'),"
                + "hint=document.getElementById('dropHint');\n"
                + "  if(!zone||!input) return;\n"
                + "  zone.addEventListener('click',function(){input.click();});\n"
                + "  ['dragenter','dragover'].forEach(function(t){zone.addEventListener(t,function(e){"
                + "e.preventDefault();zone.style.background='#F2EDDD';});});\n"
                + "  ['dragleave','drop'].forEach(function(t){zone.addEventListener(t,function(e){"
                + "e.preventDefault();zone.style.background='#FBF9F2';});});\n"
                + "  function walk(entry,out){return new Promise(function(res){\n"
                + "    if(!entry) return res();\n"
                + "    if(entry.isFile){entry.file(function(f){out.push(f);res();},function(){res();});return;}\n"
                + "    if(entry.isDirectory){var reader=entry.createReader(),all=[];(function more(){"
                + "reader.readEntries(function(list){if(!list.length){"
                + "Promise.all(all.map(function(e){return walk(e,out);})).then(function(){res();});"
                + "}else{all=all.concat([].slice.call(list));more();}},function(){res();});})();return;}\n"
                + "    res();});}\n"
                + "  zone.addEventListener('drop',function(e){\n"
                + "    var dt=e.dataTransfer,items=dt.items,files=[];\n"
                + "    function done(){\n"
                + "      var txt=files.filter(function(f){return /[.]txt$/i.test(f.name);});\n"
                + "      var box=new DataTransfer();\n"
                + "      txt.forEach(function(f){box.items.add(f);});\n"
                + "      input.files=box.files;\n"
                + "      hint.textContent=txt.length?('اتحدد '+txt.length+' ملف .txt — دوس «استيراد الملفات»'):'مفيش ملفات .txt في اللي سحبته';\n"
                + "    }\n"
                + "    if(items&&items.length&&items[0].webkitGetAsEntry){\n"
                + "      var entries=[];for(var i=0;i<items.length;i++){var en=items[i].webkitGetAsEntry();if(en)entries.push(en);}\n"
                + "      Promise.all(entries.map(function(en){return walk(en,files);})).then(done);\n"
                + "    }else{for(var k=0;k<dt.files.length;k++)files.push(dt.files[k]);done();}\n"
                + "  });\n"
                + "})();\n</script>\n";
    }

    /** The files that actually arrived, so the admin can read one or download the whole batch. */
    static String toolFilesBlock(List<Map<String, Object>> files) {
        StringBuilder sb = new StringBuilder();
        sb.append("<section class=\"courts-block\" id=\"tool-files\">")
          .append("<h2 class=\"courts-title\">ملفات الأداة اللي وصلت")
          .append("<span class=\"courts-counts\">").append(files.size()).append(" ملف</span></h2>\n");
        if (files.isEmpty()) {
            sb.append("<p class=\"courts-note\">لسه مفيش ملفات. أول ما تستورد ملفات من الأداة، هتلاقيها هنا: ")
              .append("تقدر تفتح أي ملف زي ما وصل بالظبط، أو تنزّلهم كلهم في ملف مضغوط واحد.</p>\n</section>\n");
            return sb.toString();
        }
        sb.append("<p class=\"courts-note\">كل ملف وصل من المحاكم محفوظ زي ما هو وبنفس الاسم. ")
          .append("«تنزيل» بيفتح الملف نفسه، و«تحميل كل الملفات» بينزّلهم كلهم في zip واحد.</p>\n")
          .append("<div class=\"court-tools\"><form method=\"get\" action=\"/admin/tool-files.zip\">")
          .append("<button class=\"btn small\" type=\"submit\">تحميل كل الملفات (zip)</button></form></div>\n")
          .append("<div class=\"table-wrap\"><table class=\"grid\"><thead><tr>")
          .append("<th>م</th><th>الملف</th><th>وقت الوصول</th><th>الحجم</th><th>التوقيع</th>")
          .append("<th>اتضاف</th><th>مرفوض</th><th>مكرر</th><th>تنزيل</th>")
          .append("</tr></thead><tbody>\n");
        for (Map<String, Object> f : files) {
            long id = f.get("id") instanceof Number ? ((Number) f.get("id")).longValue() : 0L;
            long size = f.get("byte_size") instanceof Number ? ((Number) f.get("byte_size")).longValue() : 0L;
            sb.append("<tr>")
              .append("<td class=\"num\">").append(id).append("</td>")
              .append("<td class=\"mono\" style=\"word-break:break-all;direction:ltr;text-align:left\">")
              .append(esc(str(f.get("file_name")))).append("</td>")
              .append("<td class=\"mono when\">").append(esc(prettyWhen(str(f.get("received_at"))))).append("</td>")
              .append("<td class=\"num\">").append(size).append("</td>")
              .append("<td>").append(signatureBadge(str(f.get("signature")))).append("</td>")
              .append("<td class=\"num\">").append(str(f.get("added"))).append("</td>")
              .append("<td class=\"num\">").append(str(f.get("rejected"))).append("</td>")
              .append("<td class=\"num\">").append(str(f.get("duplicate"))).append("</td>")
              .append("<td><a class=\"mini\" href=\"/admin/tool-file/").append(id).append("\">تنزيل</a></td>")
              .append("</tr>\n");
        }
        sb.append("</tbody></table></div>\n</section>\n");
        return sb.toString();
    }

    /** What happened to each employee row in each uploaded file, plus the totals. */
    static String importResult(int year, List<Map<String, Object>> outcomes,
                               int added, int rejected, int duplicate) {
        StringBuilder sb = new StringBuilder(head("نتيجة الاستيراد — وزارة العدل"));
        sb.append("<body class=\"admin\">\n<div class=\"band\"></div>\n<main class=\"page\">\n");
        sb.append("<section class=\"card wide\">\n");
        sb.append("<h1>نتيجة استيراد ملفات الأداة</h1>\n");
        sb.append("<p class=\"lead\">اتضاف ").append(added).append(" تسجيل · مرفوض ").append(rejected)
          .append(" · مكرر ").append(duplicate).append("</p>\n");
        sb.append("<div class=\"table-wrap\"><table class=\"grid\"><thead><tr>")
          .append("<th>الملف</th><th>المحكمة / الجهة</th><th>الموظف</th><th>الرقم</th><th>النتيجة</th><th>السبب</th>")
          .append("</tr></thead><tbody>");
        for (Map<String, Object> row : outcomes) {
            String status = str(row.get("status"));
            String label = "added".equals(status) ? "اتضاف"
                    : ("duplicate".equals(status) ? "مكرر"
                    : ("tampered".equals(status) ? "<b style=\"color:#8B2500\">متعدّل</b>" : "مرفوض"));
            sb.append("<tr>")
              .append("<td class=\"mono\">").append(esc(str(row.get("file")))).append("</td>")
              .append("<td>").append(esc(str(row.get("court")))).append("</td>")
              .append("<td class=\"name\">").append(esc(str(row.get("employee")))).append("</td>")
              .append("<td class=\"mono\">").append(esc(str(row.get("phone")))).append("</td>")
              .append("<td>").append(label).append("</td>")
              .append("<td>").append(esc(str(row.get("reason")))).append("</td>")
              .append("</tr>\n");
            if ("tampered".equals(status)) sb.append(tamperDetail(row));
        }
        sb.append("</tbody></table></div>\n");
        sb.append("<div class=\"modal-actions\"><a class=\"btn\" href=\"/admin\">رجوع للوحة الإدارة</a>")
          .append("<a class=\"btn ghost\" href=\"/admin#tool-files\">الملفات اللي وصلت</a>")
          .append("<a class=\"btn ghost\" href=\"/admin/export-imported\">تصدير المستورد إلى Excel</a></div>\n");
        sb.append("</section>\n");
        sb.append(footer(year));
        sb.append("</main>\n</body>\n</html>\n");
        return sb.toString();
    }

    /** What the signature of one arrived file said. */
    private static String signatureBadge(String state) {
        if ("ok".equals(state)) return "<span class=\"pill on\">موقّع</span>";
        if ("tampered".equals(state)) {
            return "<span class=\"pill off\" style=\"background:#FDF3F1;color:#8B2500;border-color:#E4B4A8\">"
                    + "اتعدّل</span>";
        }
        return "<span class=\"pill off\" title=\"ملف من نسخة قديمة من الأداة، مفيش توقيع\">بدون توقيع</span>";
    }

    /** What the edited file claims, so the admin sees which value was changed and to what. */
    private static String tamperDetail(Map<String, Object> row) {
        StringBuilder sb = new StringBuilder();
        sb.append("<tr><td colspan=\"6\" style=\"background:#FDF3F1;border-bottom:1px solid #E4B4A8;padding:10px\">")
          .append("<div style=\"color:#8B2500;font-size:12.5px;margin-bottom:6px\">")
          .append("القيم اللي جوه الملف المعدّل — للمراجعة بس، مش موثوقة ومش هتتسجّل:")
          .append("</div><table style=\"width:100%;border-collapse:collapse;font-size:12.5px\"><tbody>");
        String[][] pairs = {
                {"المحكمة / الجهة", "court"},
                {"الكمبيوتر", "computer"},
                {"آي بي الجهاز", "ip"},
                {"بوابة الشبكة", "gateway"},
                {"MAC الكارت", "mac"},
                {"كارت الشبكة", "adapter"},
                {"ويندوز", "windows"},
                {"وقت القراءة", "taken"}
        };
        for (String[] pair : pairs) {
            String value = str(row.get(pair[1]));
            if (value.isEmpty()) continue;
            sb.append("<tr><td style=\"width:32%;color:#7a7466;padding:2px 4px\">").append(esc(pair[0]))
              .append("</td><td class=\"mono\" style=\"direction:ltr;text-align:left;padding:2px 4px\">")
              .append(esc(value)).append("</td></tr>");
        }
        String found = str(row.get("sigFound"));
        String expected = str(row.get("sigExpected"));
        if (!found.isEmpty() || !expected.isEmpty()) {
            sb.append("<tr><td style=\"color:#7a7466;padding:2px 4px\">التوقيع الموجود</td>")
              .append("<td class=\"mono\" style=\"direction:ltr;text-align:left;word-break:break-all;padding:2px 4px\">")
              .append(esc(found)).append("</td></tr>")
              .append("<tr><td style=\"color:#7a7466;padding:2px 4px\">التوقيع الصح</td>")
              .append("<td class=\"mono\" style=\"direction:ltr;text-align:left;word-break:break-all;padding:2px 4px\">")
              .append(esc(expected)).append("</td></tr>");
        }
        sb.append("</tbody></table></td></tr>\n");
        return sb.toString();
    }

    // ------------------------------------------------------------------ utils

    private static String str(Object value) {
        return value == null ? "" : String.valueOf(value);
    }

    private static String orDash(String value) {
        return value == null || value.isBlank() ? "<span class=\"muted\">—</span>" : esc(value);
    }

    /** 2026-12-22T00:16:12.345+02:00 → 2026-12-22 00:16 */
    static String prettyWhen(String iso) {
        if (iso == null || iso.isBlank()) return "—";
        String value = iso.replace('T', ' ');
        int dot = value.indexOf('.');
        if (dot > 0) {
            int end = value.indexOf('+', dot);
            if (end < 0) end = value.indexOf('Z', dot);
            if (end < 0) end = value.length();
            value = value.substring(0, dot) + value.substring(end);
        }
        return value.length() > 16 ? value.substring(0, 16) : value;
    }

    private static String jsString(String value) {
        if (value == null || value.isEmpty()) return "''";
        return "'" + value.replace("\\", "\\\\").replace("'", "\\'").replace("\n", " ") + "'";
    }

    private static String url(String value) {
        StringBuilder sb = new StringBuilder();
        for (byte b : value.getBytes(java.nio.charset.StandardCharsets.UTF_8)) {
            int c = b & 0xFF;
            if ((c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z') || (c >= '0' && c <= '9')
                    || c == '-' || c == '_' || c == '.' || c == '~') {
                sb.append((char) c);
            } else {
                sb.append('%').append(String.format("%02X", c));
            }
        }
        return sb.toString();
    }

    static String esc(String value) {
        if (value == null) return "";
        StringBuilder sb = new StringBuilder(value.length() + 16);
        for (int i = 0; i < value.length(); i++) {
            char c = value.charAt(i);
            switch (c) {
                case '&': sb.append("&amp;"); break;
                case '<': sb.append("&lt;"); break;
                case '>': sb.append("&gt;"); break;
                case '"': sb.append("&quot;"); break;
                case '\'': sb.append("&#39;"); break;
                default: sb.append(c);
            }
        }
        return sb.toString();
    }
}
