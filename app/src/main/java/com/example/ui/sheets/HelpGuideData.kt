package com.example.ui.sheets

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.CompareArrows
import androidx.compose.material.icons.rounded.AccountTree
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.CloudDone
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.CloudUpload
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FolderDelete
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Inventory2
import androidx.compose.material.icons.rounded.Key
import androidx.compose.material.icons.rounded.Lightbulb
import androidx.compose.material.icons.rounded.LocalOffer
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Security
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.SystemUpdateAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.WarningAmber
import androidx.compose.ui.graphics.vector.ImageVector
import com.example.StudioTab

enum class HelpSection(val title: String) {
    USAGE("استخدام التطبيق"),
    UPDATE("رفع تحديث"),
    GIT("Git للمبتدئين"),
    TIPS("حلول ونصائح")
}

data class GuideItem(
    val title: String,
    val badge: String? = null,
    val badgeKind: String = "info", // success, warning, error, info, neutral
    val termLtr: String? = null,
    val summary: String,
    val steps: List<String> = emptyList(),
    val tip: String? = null,
    val icon: ImageVector,
    val targetTab: StudioTab? = null,
    val targetTabLabel: String? = null
)

object HelpGuideContent {
    val usageItems = listOf(
        GuideItem(
            title = "ربط حساب GitHub (مرة واحدة فقط)",
            badge = "الخطوة 1",
            badgeKind = "success",
            icon = Icons.Rounded.CloudDone,
            summary = "للبناء السحابي ورفع المشاريع وإدارة المستودعات تحتاج ربط حسابك في GitHub برمز وصول شخصي (Token).",
            steps = listOf(
                "اضغط على زر الحساب في الشريط العلوي (أو «ربط»).",
                "أدخل رمز GitHub Token بصلاحيتي repo و workflow ثم اضغط «التحقق والربط بحساب GitHub».",
                "اختر مستودعاً موجوداً أو اضغط «إنشاء مستودع GitHub جديد» (خاص أو عام، ويفضل تفعيل إنشاء README افتراضي)."
            ),
            tip = "لا تشارك الـ Token مع أي شخص؛ التطبيق يحفظه مشفراً داخل جهازك."
        ),
        GuideItem(
            title = "استيراد المشروع من تبويب المشروع",
            badge = "الخطوة 2",
            badgeKind = "success",
            icon = Icons.Rounded.Archive,
            summary = "يمكنك استيراد مشروع أندرويد جاهز أو تحويل موقع ويب إلى تطبيق.",
            steps = listOf(
                "اختر «استيراد ZIP» لملف مشروع مضغوط، أو «مجلد مشروع»، أو «ملفات متعددة».",
                "لتحويل موقع أو تطبيق ويب إلى APK اختر «تحويل Web إلى APK».",
                "سيحلّل التطبيق اسم الحزمة والنسخة والصلاحيات ويكتشف ملفات Keystore المفقودة تلقائياً."
            ),
            targetTab = StudioTab.PROJECT,
            targetTabLabel = "افتح تبويب المشروع"
        ),
        GuideItem(
            title = "ضبط الهوية ومفتاح التوقيع",
            badge = "الخطوة 3",
            badgeKind = "success",
            icon = Icons.Rounded.Tune,
            summary = "تحكم في اسم التطبيق ورقم الإصدار ومستويات SDK والصلاحيات والتوقيع الرقمي.",
            steps = listOf(
                "اختر نوع البناء: Debug (للتجربة السريعة) أو Release (للإصدار الرسمي الموقّع).",
                "إذا ظهر تنبيه بنقص debug.keystore أو my-upload-key.jks اضغط «إنشاء وإضافة ملفات Keystore المفقودة للمشروع».",
                "لبناء Release موقّع: أنشئ مفتاح PKCS12 أو استورد مفتاح (.jks / .p12) موجود، ثم اضغط «رفع كـ Secrets»."
            ),
            tip = "احتفظ بنسخة احتياطية من مفتاح التوقيع وكلمة مروره لأن تحديث التطبيق لاحقاً يتطلب نفس المفتاح.",
            targetTab = StudioTab.SETTINGS,
            targetTabLabel = "افتح تبويب الإعدادات"
        ),
        GuideItem(
            title = "اختيار أو تعديل Workflow وبناء APK",
            badge = "الخطوة 4",
            badgeKind = "success",
            icon = Icons.Rounded.Build,
            summary = "اختر قالب بناء جاهزاً أو عدّل ملف YAML واحفظه بشكل دائم لاستخدامه مع كل مشاريعك.",
            steps = listOf(
                "اختر قالباً مثل Android Debug APK (افتراضي) أو Android Release موقّع.",
                "بعد أي تعديل في المحرر اضغط «حفظ التعديل» أو «حفظ كجديد» و«ربط بالمستودع الحالي».",
                "إذا ظهر تنبيه أصفر عن قالب قديم (مثل setup-android أو setup-gradle مع arguments) اضغط زر الإصلاح التلقائي.",
                "اضغط «رفع وبناء APK تلقائياً عبر GitHub»."
            ),
            tip = "لتحديث ملف البناء فقط دون إعادة رفع المشروع استخدم زر «رفع ملف Workflow فقط إلى المستودع».",
            targetTab = StudioTab.BUILD,
            targetTabLabel = "افتح تبويب البناء"
        ),
        GuideItem(
            title = "متابعة الرفع وتنزيل ملف APK",
            badge = "الخطوة 5",
            badgeKind = "success",
            icon = Icons.Rounded.Download,
            summary = "جميع عمليات الرفع والتنزيل تدعم الإيقاف المؤقت والاستئناف التلقائي عند انقطاع الإنترنت.",
            steps = listOf(
                "في تبويب «الرفع» تابع رفع ملفات المشروع ويمكنك الإيقاف أو الاستئناف في أي وقت.",
                "بعد انتهاء البناء افتح تبويب «البناء» واضغط «تنزيل» بجانب ملف الـ Artifact.",
                "في تبويب «التنزيلات» يمكنك إيقاف واستكمال التحميل ثم مشاركة أو تثبيت ملف APK."
            ),
            targetTab = StudioTab.TRANSFERS,
            targetTabLabel = "افتح تبويب التنزيلات"
        )
    )

    val updateItems = listOf(
        GuideItem(
            title = "استيراد النسخة الجديدة على نفس المستودع",
            badge = "تحديث ذكي",
            badgeKind = "info",
            icon = Icons.Rounded.SystemUpdateAlt,
            summary = "عندما تعدّل كود مشروعك وتريد رفع تحديث فوق النسخة الموجودة على GitHub:",
            steps = listOf(
                "تأكد أولاً أنك اخترت نفس المستودع المرتبط بالمشروع من الشريط العلوي.",
                "افتح تبويب «المشروع» واستورد ملف ZIP الجديد أو المجلد المحدّث.",
                "ستظهر تلقائياً نافذة «تم رصد تحديث لبيانات التطبيق!» تقارن القيم القديمة (أحمر) بالجديدة (أخضر).",
                "اختر ما تريد تحديثه واضغط «تطبيق المختار»، أو اضغط «اعتماد كل الجديد»."
            ),
            targetTab = StudioTab.PROJECT,
            targetTabLabel = "افتح تبويب المشروع"
        ),
        GuideItem(
            title = "شروط قبول التحديث فوق التطبيق المثبت على الهاتف",
            badge = "مهم جداً",
            badgeKind = "warning",
            icon = Icons.Rounded.Key,
            summary = "حتى يتثبّت الإصدار الجديد كتحديث فوق التطبيق القديم بدون حذف بيانات المستخدم:",
            steps = listOf(
                "أبقِ Application ID (Package Name) كما هو بدون تغيير.",
                "ارفع Version Code برقم أعلى (مثلاً من 1 إلى 2) وعدّل Version Name (مثلاً من 1.0 إلى 1.1).",
                "في بناء Release استخدم نفس ملف Keystore ونفس كلمة المرور القديمة تماماً."
            ),
            tip = "إذا تغيّر الـ Application ID سيُثبّت التطبيق كبرنامج ثانٍ منفصل؛ وإذا تغيّر المفتاح سيرفض أندرويد التحديث.",
            targetTab = StudioTab.SETTINGS,
            targetTabLabel = "تحقق من الإعدادات"
        ),
        GuideItem(
            title = "إعادة الرفع والبناء تلقائياً",
            badge = "الخطوة الأخيرة",
            badgeKind = "success",
            icon = Icons.Rounded.Inventory2,
            summary = "بعد التأكد من القيم الجديدة والمفتاح، افتح تبويب «البناء» واضغط «رفع وبناء APK تلقائياً عبر GitHub».",
            steps = listOf(
                "سيُرفع التحديث فقط مع إمكانية الاستئناف لو انقطع الاتصال.",
                "بعد انتهاء GitHub Actions افتح «التنزيلات» لتنزيل APK الإصدار الجديد."
            ),
            targetTab = StudioTab.BUILD,
            targetTabLabel = "افتح تبويب البناء"
        )
    )

    val gitItems = listOf(
        GuideItem(
            title = "ما هو Git؟ (فكرة بسيطة للمبتدئ)",
            badge = "أساسيات",
            badgeKind = "info",
            icon = Icons.Rounded.History,
            summary = "تخيّل Git كآلة زمن لمشروعك تحفظ لقطات (نسخاً) من عملك حتى لا يضيع أي تعديل وتعرف دائماً ما تغيّر ومتى.",
            steps = listOf(
                "المستودع البعيد (Remote): نسختك المحفوظة على الإنترنت في GitHub.",
                "النسخة المحلية (Local): نسختك الموجودة داخل هاتفك.",
                "اللقطة (Commit): نقطة حفظ لوصف تعديل معيّن يمكنك الرجوع لها لاحقاً."
            )
        ),
        GuideItem(
            title = "استنساخ المستودع إلى الهاتف",
            termLtr = "Clone",
            badge = "مزامنة",
            badgeKind = "info",
            icon = Icons.Rounded.CloudDownload,
            summary = "يُستخدم لأول مرة فقط لتنزيل مستودع كامل من GitHub إلى هاتفك حتى تعمل عليه بأدوات Git.",
            tip = "بعد اختيار المستودع من الشريط العلوي، اضغط زر Clone في أعلى تبويب Git."
        ),
        GuideItem(
            title = "سحب آخر التعديلات من GitHub",
            termLtr = "Pull",
            badge = "مزامنة",
            badgeKind = "success",
            icon = Icons.Rounded.Sync,
            summary = "يجلب أحدث التعديلات الموجودة على GitHub ويدمجها مع نسختك في الهاتف. استخدمه دائماً قبل البدء بالتعديل."
        ),
        GuideItem(
            title = "رفع تعديلاتك المحفوظة إلى GitHub",
            termLtr = "Push",
            badge = "مزامنة",
            badgeKind = "success",
            icon = Icons.Rounded.CloudUpload,
            summary = "يرسل اللقطات (Commits) التي حفظتها محلياً في هاتفك إلى GitHub. بدون Push تبقى تعديلاتك في الهاتف فقط."
        ),
        GuideItem(
            title = "فحص التحديثات بدون دمج",
            termLtr = "Fetch",
            badge = "أداة متقدمة",
            badgeKind = "neutral",
            icon = Icons.Rounded.Sync,
            summary = "يتحقق مما إذا كانت هناك تعديلات جديدة على GitHub دون تغيير أو دمج أي ملف في نسختك المحلية."
        ),
        GuideItem(
            title = "معاينة الفرق وتجهيز الملفات وحفظ لقطة",
            termLtr = "Diff • Stage All • Commit",
            badge = "العمل اليومي",
            badgeKind = "info",
            icon = Icons.AutoMirrored.Rounded.CompareArrows,
            summary = "عند تعديل أي ملف، سيظهر تلقائياً في قائمة التغييرات داخل تبويب Git.",
            steps = listOf(
                "اضغط أيقونة المقارنة بجانب الملف (Diff) لترى الأسطر المضافة بالأخضر (+) والمحذوفة بالأحمر (-).",
                "اضغط «Stage All» لتجهيز الملفات للحفظ (مثل وضع الأغراض في صندوق قبل إغلاقه).",
                "اكتب رسالة واضحة تصف التعديل (مثال: إصلاح شاشة الإعدادات).",
                "اضغط «إنشاء Commit» لحفظ اللقطة محلياً، ثم اضغط Push لرفعها إلى GitHub."
            )
        ),
        GuideItem(
            title = "الفروع والدمج (تجربة ميزات بأمان)",
            termLtr = "Branch • Checkout • Merge",
            badge = "الفروع",
            badgeKind = "info",
            icon = Icons.Rounded.AccountTree,
            summary = "الفرع الأساسي (main) يُفضّل أن يكون دائماً شغالاً. لتجربة ميزة جديدة أنشئ فرعاً منفصلاً:",
            steps = listOf(
                "اضغط «فرع جديد» واكتب اسماً مثل feature/dark-mode ثم «إنشاء وانتقال».",
                "زر «انتقال» (Checkout) يبدّل بين الفروع.",
                "أيقونة الدمج (Merge) تنقل تعديلات فرع إلى فرعك الحالي بعد التأكد من نجاحها.",
                "أيقونة الحذف تزيل الفرع بعد الانتهاء منه."
            )
        ),
        GuideItem(
            title = "التخزين المؤقت للتعديلات غير المكتملة",
            termLtr = "Stash / Pop",
            badge = "أداة متقدمة",
            badgeKind = "warning",
            icon = Icons.Rounded.Bookmark,
            summary = "لو كنت وسط تعديل لم يكتمل وتحتاج للانتقال إلى فرع آخر أو عمل Pull:",
            steps = listOf(
                "اضغط Stash لإخفاء تعديلاتك مؤقتاً في مكان آمن دون حذفها.",
                "نفّذ عملك (تبديل فرع أو Pull).",
                "اضغط Pop لاسترجاع التعديلات كما تركتها بالضبط."
            )
        ),
        GuideItem(
            title = "وسوم الإصدارات المهمة",
            termLtr = "Tags",
            badge = "أداة متقدمة",
            badgeKind = "neutral",
            icon = Icons.Rounded.LocalOffer,
            summary = "علامة دائمة تُلصق على Commit مهم (مثل v1.0.0 أو v1.2.0) حتى يسهل العودة لنفس نسخة الإصدار لاحقاً."
        ),
        GuideItem(
            title = "حذف مجلدات مباشرة في المستودع البعيد",
            badge = "أداة GitHub",
            badgeKind = "error",
            icon = Icons.Rounded.FolderDelete,
            summary = "يمكّنك من تصفح ملفات المستودع على GitHub وحذف أي مجلد قديم أو خاطئ دفعة واحدة بعملية Commit نظيفة.",
            targetTab = StudioTab.GIT,
            targetTabLabel = "افتح تبويب Git"
        )
    )

    val tipsItems = listOf(
        GuideItem(
            title = "تحذير google-services.json مفقود",
            termLtr = "File google-services.json is missing",
            badge = "تحذير فقط",
            badgeKind = "warning",
            icon = Icons.Rounded.WarningAmber,
            summary = "هذا التحذير لا يوقف البناء إطلاقاً. لا تحتاج لإضافة هذا الملف إلا إذا كان تطبيقك يستخدم خدمات Firebase فعلياً."
        ),
        GuideItem(
            title = "تحذيرات Node.js 20 و Broken pipe",
            termLtr = "Node.js 20 deprecated • Broken pipe",
            badge = "طبيعي / تجاهله",
            badgeKind = "neutral",
            icon = Icons.Rounded.CheckCircle,
            summary = "تحذيرات طبيعية في سجلات GitHub Actions لا تسبب فشل البناء. عبارة Broken pipe تظهر لأن yes يتوقف تلقائياً بمجرد قبول التراخيص."
        ),
        GuideItem(
            title = "إذا فشل زر Push بسبب تعديلات بعيدة",
            badge = "حل سريع",
            badgeKind = "info",
            icon = Icons.Rounded.Lightbulb,
            summary = "يحدث ذلك عندما توجد تعديلات جديدة على GitHub ليست موجودة على هاتفك.",
            steps = listOf(
                "اضغط زر Pull أولاً لسحب التعديلات الجديدة ودمجها.",
                "إذا ظهر تعارض راجع الملف، ثم أعد الضغط على Push."
            ),
            targetTab = StudioTab.GIT,
            targetTabLabel = "افتح تبويب Git"
        ),
        GuideItem(
            title = "أخطاء قوالب Workflow القديمة",
            termLtr = "setup-android • setup-gradle arguments",
            badge = "إصلاح تلقائي",
            badgeKind = "error",
            icon = Icons.Rounded.Build,
            summary = "القوالب القديمة التي تستخدم setup-android@v3 أو تمرّر arguments: داخل setup-gradle@v4 تفشل على خوادم GitHub الحديثة.",
            steps = listOf(
                "افتح تبويب البناء وحدّد القالب.",
                "اضغط زر الإصلاح التلقائي في الشريط الأصفر إن ظهر، ثم احفظ القالب وأعد رفع الـ Workflow."
            ),
            targetTab = StudioTab.BUILD,
            targetTabLabel = "افتح تبويب البناء"
        ),
        GuideItem(
            title = "أمان التوكن ومفتاح التوقيع",
            badge = "أمان",
            badgeKind = "success",
            icon = Icons.Rounded.Security,
            summary = "تجنب إرسال GitHub Token أو ملف Keystore (.jks / .p12) وكلمة مروره لأي شخص، ولا ترفعه كمصدر علني في مستودع عام.",
            tip = "استخدم GitHub Secrets لتخزين بيانات التوقيع عند بناء نسخ Release."
        ),
        GuideItem(
            title = "تذكير عند مشاركة أو تثبيت APK",
            badge = "نصيحة",
            badgeKind = "info",
            icon = Icons.Rounded.Save,
            summary = "إذا كان التطبيق يُبنى بنجاح لكن ملف التثبيت يرفض التحديث فوق النسخة القديمة، تأكد من رفع Version Code ومطابقة Application ID ومفتاح التوقيع."
        )
    )

    fun itemsFor(section: HelpSection): List<GuideItem> = when (section) {
        HelpSection.USAGE -> usageItems
        HelpSection.UPDATE -> updateItems
        HelpSection.GIT -> gitItems
        HelpSection.TIPS -> tipsItems
    }
}
