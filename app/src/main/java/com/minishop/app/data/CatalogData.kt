package com.minishop.app.data

import com.minishop.app.R
import com.minishop.app.model.*
import java.text.NumberFormat
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object CatalogData {
    const val SYSTEM_FEE_PER_ITEM = 1000L
    const val SHIPPING_FEE_SIZE_S = 7000L
    const val SHIPPING_FEE_SIZE_M = 10000L
    const val SHIPPING_FEE_SIZE_L_PLUS = 15000L

    const val LAK_PER_THB = 690.0
    const val LAK_PER_USD = 23000.0
    const val LAK_PER_CNY = 3400.0

    val ORDER_TRACKING_STEPS = listOf(
        "ຮ້ານຄ້າຮັບອໍເດີ້ແລ້ວ",
        "ກຳລັງກຽມອໍເດີ້",
        "ຝາກອໍເດີ້ແລ້ວ",
        "ກຳລັງຢູ່ໃນການຈັດສົ່ງ",
        "ອໍເດີ້ເຖິງປາຍທາງແລ້ວ"
    )

    val COLOR_SKY = ProductVariant("sky-blue", "sky", "ສີຟ້າອ່ອນ", "#38BDF8")
    val COLOR_BLACK = ProductVariant("matte-black", "black", "ສີດຳ", "#0F172A")
    val COLOR_RED = ProductVariant("crimson-red", "red", "ສີແດງ", "#E11D48")
    val COLOR_WHITE = ProductVariant("pearl-white", "white", "ສີຂາວ", "#F8FAFC")
    val COLOR_MINT = ProductVariant("mint-green", "mint", "ສີຂຽວມິ້ນ", "#10B981")

    val DEFAULT_VARIANTS = listOf(COLOR_SKY, COLOR_BLACK, COLOR_RED, COLOR_WHITE)

    fun defaultSizesFor(category: String): List<ProductSize> = when (category) {
        "clothing" -> listOf(
            ProductSize("size-s", "S", "Chest 38\" · Length 26\"", 0L, 0.86),
            ProductSize("size-m", "M", "Chest 41\" · Length 27.5\"", 25000L, 1.0),
            ProductSize("size-l", "L / XL", "Chest 45\" · Length 29\"", 55000L, 1.14)
        )
        "drinkware" -> listOf(
            ProductSize("size-350", "350 ml (S)", "15 cm · Compact", 0L, 0.86),
            ProductSize("size-500", "500 ml (M)", "19 cm · Standard", 35000L, 1.0),
            ProductSize("size-750", "750 ml (L)", "24 cm · Large", 75000L, 1.14)
        )
        "audio-tech" -> listOf(
            ProductSize("size-s", "S · Mini", "Compact portable", 0L, 0.86),
            ProductSize("size-m", "M · Standard", "Everyday edition", 65000L, 1.0),
            ProductSize("size-l", "L · Pro", "Studio / Pro size", 145000L, 1.14)
        )
        "bags" -> listOf(
            ProductSize("size-s-13", "S (13\")", "32 × 24 × 10 cm", 0L, 0.86),
            ProductSize("size-m-14", "M (14\")", "38 × 30 × 14 cm", 45000L, 1.0),
            ProductSize("size-l-16", "L (16\")", "43 × 34 × 16 cm", 95000L, 1.14)
        )
        else -> listOf(
            ProductSize("size-s", "S · Mini", "12 × 12 × 16 cm", 0L, 0.86),
            ProductSize("size-m", "M · Standard", "16 × 16 × 22 cm", 50000L, 1.0),
            ProductSize("size-l", "L · Room+", "22 × 22 × 28 cm", 110000L, 1.14)
        )
    }

    fun getShippingFeeForSize(size: ProductSize?): Long {
        if (size == null) return SHIPPING_FEE_SIZE_M
        val id = size.id.lowercase()
        val label = size.label.lowercase()
        return when {
            size.scaleFactor > 1.05 || id.contains("size-l") || id.contains("750") || id.contains("16") || label.contains("pro") || label.contains("room+") -> SHIPPING_FEE_SIZE_L_PLUS
            size.scaleFactor < 0.95 || id.contains("size-s") || id.contains("350") || id.contains("13") || label.contains("mini") -> SHIPPING_FEE_SIZE_S
            else -> SHIPPING_FEE_SIZE_M
        }
    }

    fun calculateCheckoutTotals(items: List<CartItem>, discountRate: Double = 0.0): CheckoutTotals {
        if (items.isEmpty()) return CheckoutTotals()
        var totalUnits = 0
        var subtotal = 0L
        var shippingFee = 0L
        for (item in items) {
            totalUnits += item.quantity
            subtotal += item.unitPrice * item.quantity
            shippingFee += getShippingFeeForSize(item.selectedSize) * item.quantity
        }
        val discountAmount = (subtotal * discountRate).roundToLong()
        val discountedSubtotal = (subtotal - discountAmount).coerceAtLeast(0L)
        val systemFee = totalUnits * SYSTEM_FEE_PER_ITEM
        val total = discountedSubtotal + systemFee + shippingFee
        return CheckoutTotals(
            selectedLineCount = items.size,
            totalUnits = totalUnits,
            subtotal = subtotal,
            discountAmount = discountAmount,
            discountedSubtotal = discountedSubtotal,
            systemFee = systemFee,
            shippingFee = shippingFee,
            total = total
        )
    }

    fun formatPrice(amountKip: Long, currency: AppCurrency): String {
        val sign = if (amountKip < 0) "-" else ""
        val absKip = abs(amountKip)
        val intFmt = NumberFormat.getNumberInstance(Locale.US)
        return when (currency) {
            AppCurrency.LAK -> "${sign}₭${intFmt.format(absKip)}"
            AppCurrency.THB -> {
                if (absKip == 0L) "฿0"
                else "${sign}฿${String.format(Locale.US, "%,.0f", absKip / LAK_PER_THB)}"
            }
            AppCurrency.CNY -> {
                if (absKip == 0L) "¥0"
                else "${sign}¥${String.format(Locale.US, "%,.1f", absKip / LAK_PER_CNY)}"
            }
            AppCurrency.USD -> {
                if (absKip == 0L) "$0.00"
                else "${sign}$${String.format(Locale.US, "%,.2f", absKip / LAK_PER_USD)}"
            }
        }
    }

    fun resolveDrawableRes(imagePath: String): Int = when {
        imagePath.contains("hero_minishop") -> R.drawable.hero_minishop_collection
        imagePath.contains("tshirt") -> R.drawable.prod_sky_tshirt
        imagePath.contains("hoodie") -> R.drawable.prod_sky_hoodie
        imagePath.contains("tumbler") -> R.drawable.prod_ceramic_tumbler
        imagePath.contains("headphones") -> R.drawable.prod_sky_headphones
        imagePath.contains("desk_lamp") -> R.drawable.prod_desk_lamp
        imagePath.contains("canvas_tote") -> R.drawable.prod_canvas_tote
        imagePath.contains("linen_pouch") -> R.drawable.prod_linen_pouch
        imagePath.contains("aroma_diffuser") -> R.drawable.prod_aroma_diffuser
        imagePath.contains("img_default_qr") -> R.drawable.img_default_qr
        else -> R.drawable.prod_sky_tshirt
    }

    fun bankDrawableRes(bankId: String): Int = when (bankId) {
        "ldb" -> R.drawable.logo_bank_ldb
        "jdb" -> R.drawable.logo_bank_jdb
        "indochina" -> R.drawable.logo_bank_indochina
        else -> R.drawable.logo_bank_bcel
    }

    fun carrierDrawableRes(carrierId: String): Int = when (carrierId) {
        "anousith" -> R.drawable.logo_carrier_anousith
        else -> R.drawable.logo_carrier_hal
    }

    data class ShippingCarrier(
        val id: String,
        val value: String,
        val labels: Map<AppLanguage, String>,
        val subtitle: Map<AppLanguage, String>
    )

    val SHIPPING_CARRIERS = listOf(
        ShippingCarrier(
            id = "hal",
            value = "ຂົນສົ່ງ HAL Logistics (ຮຸ່ງອາລຸນ)",
            labels = mapOf(
                AppLanguage.LO to "ຮຸ່ງອາລຸນ ໂລຈິສຕິກ (HAL Logistics)",
                AppLanguage.TH to "รุ่งอรุณ โลจิสติกส์ (HAL Logistics)",
                AppLanguage.EN to "HAL Logistics",
                AppLanguage.ZH to "HAL 物流 (Rung Arun)"
            ),
            subtitle = mapOf(
                AppLanguage.LO to "ຂົນສົ່ງດ່ວນ HAL ທົ່ວປະເທດລາວ",
                AppLanguage.TH to "ขนส่งด่วน HAL ทั่วประเทศลาว",
                AppLanguage.EN to "Nationwide Express Delivery",
                AppLanguage.ZH to "全老挝快速物流配送"
            )
        ),
        ShippingCarrier(
            id = "anousith",
            value = "ຂົນສົ່ງ Anousith Express (ອານຸສິດ)",
            labels = mapOf(
                AppLanguage.LO to "ອານຸສິດ ເອັກສ໌ເພຣດ (Anousith Express)",
                AppLanguage.TH to "อนุชิต เอ็กซ์เพรส (Anousith Express)",
                AppLanguage.EN to "Anousith Express",
                AppLanguage.ZH to "Anousith 快递"
            ),
            subtitle = mapOf(
                AppLanguage.LO to "ຂົນສົ່ງອານຸສິດ ຄອບຄຸມທຸກແຂວງ",
                AppLanguage.TH to "ขนส่งอนุชิต ครอบคลุมทุกแขวง",
                AppLanguage.EN to "All-Province Courier Service",
                AppLanguage.ZH to "覆盖老挝全境快递网点"
            )
        )
    )

    val LAO_PROVINCES: Map<String, List<String>> = linkedMapOf(
        "ນະຄອນຫຼວງວຽງຈັນ" to listOf("ເມືອງຈັນທະບູລີ", "ເມືອງສີໂຄດຕະບອງ", "ເມືອງໄຊເສດຖາ", "ເມືອງສີສັດຕະນາກ", "ເມືອງນາຊາຍທອງ", "ເມືອງໄຊທານີ", "ເມືອງຫາດຊາຍຟອງ", "ເມືອງສັງທອງ", "ເມືອງປາກງື່ມ"),
        "ແຂວງຫຼວງພະບາງ" to listOf("ນະຄອນຫຼວງພະບາງ", "ເມືອງຊຽງເງິນ", "ເມືອງນານ", "ເມືອງປາກອູ", "ເມືອງນ້ຳບາກ", "ເມືອງງອຍ"),
        "ແຂວງສະຫວັນນະເຂດ" to listOf("ນະຄອນໄກສອນ ພົມວິຫານ", "ເມືອງອຸທຸມພອນ", "ເມືອງອາດສະພັງທອງ", "ເມືອງພີນ", "ເມືອງເຊໂປນ", "ເມືອງສອງຄອນ"),
        "ແຂວງຈຳປາສັກ" to listOf("ນະຄອນປາກເຊ", "ເມືອງຊະນະສົມບູນ", "ເມືອງບາຈຽງຈະເລີນສຸກ", "ເມືອງປາກຊ່ອງ", "ເມືອງໂພນທອງ", "ເມືອງໂຂງ"),
        "ແຂວງວຽງຈັນ" to listOf("ເມືອງໂພນໂຮງ", "ເມືອງທຸລະຄົມ", "ເມືອງວັງວຽງ", "ເມືອງກາສີ", "ເມືອງເຟືອງ"),
        "ແຂວງບໍລິຄຳໄຊ" to listOf("ເມືອງປາກຊັນ", "ເມືອງທ່າພະບາດ", "ເມືອງປາກກະດິງ", "ເມືອງຄຳເກີດ"),
        "ແຂວງຄຳມ່ວນ" to listOf("ເມືອງທ່າແຂກ", "ເມືອງມະຫາໄຊ", "ເມືອງໜອງບົກ", "ເມືອງຫີນບູນ"),
        "ແຂວງຊຽງຂວາງ" to listOf("ເມືອງແປກ", "ເມືອງຄຳ", "ເມືອງໜອງແຮດ", "ເມືອງຄູນ"),
        "ແຂວງໄຊຍະບູລີ" to listOf("ເມືອງໄຊຍະບູລີ", "ເມືອງຫົງສາ", "ເມືອງປາກລາຍ", "ເມືອງບໍ່ແຕນ"),
        "ແຂວງອຸດົມໄຊ" to listOf("ເມືອງໄຊ", "ເມືອງຫຼາ", "ເມືອງນາໝໍ້", "ເມືອງຮຸນ"),
        "ແຂວງຫຼວງນ້ຳທາ" to listOf("ເມືອງຫຼວງນ້ຳທາ", "ເມືອງສິງ", "ເມືອງລອງ", "ເມືອງວຽງພູຄາ"),
        "ແຂວງບໍ່ແກ້ວ" to listOf("ເມືອງຫ້ວຍຊາຍ", "ເມືອງຕົ້ນເຜິ້ງ", "ເມືອງເມິງ"),
        "ແຂວງຜົ້ງສາລີ" to listOf("ເມືອງຜົ້ງສາລີ", "ເມືອງຂວາ", "ເມືອງບຸນເໜືອ"),
        "ແຂວງຫົວພັນ" to listOf("ເມືອງຊຳເໜືອ", "ເມືອງວຽງໄຊ", "ເມືອງຊຽງຄໍ້"),
        "ແຂວງສາລະວັນ" to listOf("ເມືອງສາລະວັນ", "ເມືອງຄົງເຊໂດນ", "ເມືອງເລົ່າງາມ"),
        "ແຂວງເຊກອງ" to listOf("ເມືອງລະມາມ", "ເມືອງທ່າແຕງ"),
        "ແຂວງອັດຕະປື" to listOf("ເມືອງສາມັກຄີໄຊ", "ເມືອງໄຊເສດຖາ"),
        "ແຂວງໄຊສົມບູນ" to listOf("ເມືອງອະນຸວົງ", "ເມືອງລ້ອງແຈ້ງ")
    )

    val SAMPLE_STORES: List<StoreProfile> = listOf(
        StoreProfile("st-01", "Vientiane Urban Store", mapOf("lo" to "ນະຄອນຫຼວງວຽງຈັນ", "th" to "เวียงจันทน์", "en" to "Vientiane", "zh" to "万象")),
        StoreProfile("st-02", "Champa Style House", mapOf("lo" to "ນະຄອນຫຼວງວຽງຈັນ", "th" to "เวียงจันทน์", "en" to "Vientiane", "zh" to "万象")),
        StoreProfile("st-03", "Mekong Living Studio", mapOf("lo" to "ຫຼວງພະບາງ", "th" to "หลวงพระบาง", "en" to "Luang Prabang", "zh" to "琅勃拉邦")),
        StoreProfile("st-04", "Sabaidee Home Mall", mapOf("lo" to "ສະຫວັນນະເຂດ", "th" to "สะหวันนะเขต", "en" to "Savannakhet", "zh" to "沙湾拿吉")),
        StoreProfile("st-05", "Dara Minimalist Shop", mapOf("lo" to "ປາກເຊ ຈຳປາສັກ", "th" to "ปากเซ จำปาสัก", "en" to "Pakse", "zh" to "巴色")),
        StoreProfile("st-06", "Skyline Lifestyle Co.", mapOf("lo" to "ນະຄອນຫຼວງວຽງຈັນ", "th" to "เวียงจันทน์", "en" to "Vientiane", "zh" to "万象")),
        StoreProfile("st-07", "Namsong Gear & Bags", mapOf("lo" to "ວັງວຽງ", "th" to "วังเวียง", "en" to "Vang Vieng", "zh" to "万荣")),
        StoreProfile("st-08", "Vela Drinkware Lab", mapOf("lo" to "ນະຄອນຫຼວງວຽງຈັນ", "th" to "เวียงจันทน์", "en" to "Vientiane", "zh" to "万象"))
    )

    fun getProductStoreMeta(product: Product, language: AppLanguage): ProductStoreMeta {
        val seed = abs((product.id + product.sku).hashCode())
        val store = SAMPLE_STORES.firstOrNull { it.id == product.storeId }
            ?: SAMPLE_STORES[seed % SAMPLE_STORES.size]
        val ratings = listOf(4.7, 4.8, 4.9, 4.9, 5.0, 4.8)
        val rating = ratings[seed % ratings.size]
        val reviewCount = (product.soldCount * 0.18).toInt().coerceAtLeast(18)
        val reviewerNames = when (language) {
            AppLanguage.LO -> listOf("ນາງ ມະນີວັນ ພ.", "ທ້າວ ສົມພອນ ກ.", "ນາງ ດາລາວັນ ສ.", "ທ້າວ ຄຳຫຼ້າ ວ.")
            AppLanguage.TH -> listOf("คุณพลอยใส พ.", "คุณสมพร ก.", "คุณดาราวัน ส.", "คุณธนากร ว.")
            AppLanguage.EN -> listOf("Manivanh P.", "Somphone K.", "Dalavanh S.", "Khamla V.")
            AppLanguage.ZH -> listOf("玛尼万 P.", "颂蓬 K.", "达拉万 S.", "坎拉 V.")
        }
        val comments = when (language) {
            AppLanguage.LO -> listOf(
                "ສິນຄ້າງາມກົງປົກ ຄຸນນະພາບດີຫຼາຍ ແພັກມາຢ່າງດີ ສົ່ງໄວຜ່ານຂົນສົ່ງຮອດປາຍທາງປອດໄພ!",
                "ໃຊ້ງານດີແທ້ໆ ວັດສະດຸແຂງແຮງ ສີສັນສວຍງາມຄືໃນຮູບ ຄຸ້ມຄ່າກັບລາຄາ.",
                "ສັ່ງມື້ວານ ມື້ນີ້ໄດ້ຮັບແລ້ວ ຮ້ານຄ້າບໍລິການດີຫຼາຍ ຂະໜາດພໍດີ ໃຫ້ 5 ດາວ!"
            )
            AppLanguage.TH -> listOf(
                "สินค้าตรงปกมาก คุณภาพดีเกินราคา แพ็คมาแน่นหนา ส่งไวถึงสาขาปลอดภัย!",
                "ใช้งานดีมาก วัสดุดี สีสวยเหมือนในรูปทุกอย่าง คุ้มค่าสุดๆ",
                "จัดส่งรวดเร็วมาก ไซซ์พอดีเป๊ะ ประทับใจให้ 5 ดาวเต็มครับ"
            )
            AppLanguage.EN -> listOf(
                "Exactly as pictured! Great build quality, well-packed, and fast branch delivery.",
                "Impressed with the material and finish. Color matches the preview accurately.",
                "Super fast dispatch and friendly shop service. Easy 5 stars!"
            )
            AppLanguage.ZH -> listOf(
                "实物和图片完全一致！做工精致、包装结实，快递很快送到网点！",
                "材质和质感超出预期，颜色很正，性价比超高。",
                "发货速度非常快，尺码标准刚好合适，必须给五星好评！"
            )
        }
        val dates = when (language) {
            AppLanguage.LO -> listOf("2 ມື້ກ່ອນ", "4 ມື້ກ່ອນ", "1 ອາທິດກ່ອນ")
            AppLanguage.TH -> listOf("2 วันที่แล้ว", "4 วันที่แล้ว", "1 สัปดาห์ที่แล้ว")
            AppLanguage.EN -> listOf("2 days ago", "4 days ago", "1 week ago")
            AppLanguage.ZH -> listOf("2天前", "4天前", "1周前")
        }
        val reviews = (0..2).map { idx ->
            val v = product.variants.getOrNull((seed + idx) % product.variants.size.coerceAtLeast(1))
            val s = product.sizes.getOrNull((seed + idx) % product.sizes.size.coerceAtLeast(1))
            ProductReview(
                id = "${product.id}-rev-$idx",
                reviewerName = reviewerNames[(seed + idx) % reviewerNames.size],
                rating = if (idx == 2 && rating < 4.9) 4 else 5,
                dateLabel = dates[idx % dates.size],
                variantBought = listOfNotNull(v?.label, s?.label).joinToString(" · "),
                comment = comments[(seed + idx) % comments.size]
            )
        }
        return ProductStoreMeta(store, rating, product.soldCount, reviewCount, reviews)
    }

    val DEFAULT_PRODUCTS: List<Product> = listOf(
        Product(
            id = "ms-clt-001", sku = "MS-CLT-001",
            name = "ເສື້ອຢືດຜ້າຝ້າຍຄອດຕອນ 100% Cloud Soft Tee",
            nameTh = "เสื้อยืดผ้าฝ้ายคอตตอน 100% Cloud Soft Tee",
            nameEn = "Cloud Soft 100% Cotton Crew Tee",
            nameZh = "Cloud Soft 纯棉圆领T恤",
            category = "clothing", categoryLabel = "ເສື້ອຜ້າ ແລະ ແຟຊັນ",
            price = 185000L, originalPrice = 230000L, discountPercent = 20, buyOneGetOne = true,
            soldCount = 1890, stock = 48,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ຊື້ 1 ແຖມ 1 · ຮັບເສື້ອ 2 ໂຕທັນທີ",
            image = "prod_sky_tshirt", storeId = "st-01",
            description = "ເສື້ອຢືດຜ້າຝ້າຍ Combed Cotton ລະບາຍອາກາດດີ ນຸ່ມສະບາຍຜິວ ບໍ່ຫົດຕົວຫຼັງຊັກ ໃສ່ໄດ້ທັງຍິງ ແລະ ຊາຍ",
            specs = "100% Combed Cotton 220gsm · Unisex Fit",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("clothing")
        ),
        Product(
            id = "ms-drk-002", sku = "MS-DRK-002",
            name = "ກະຕຸກນ້ຳເກັບອຸນຫະພູມເຊຣາມິກ Sky Insulated",
            nameTh = "กระติกน้ำเก็บอุณหภูมิเซรามิก Sky Insulated",
            nameEn = "Sky Ceramic Insulated Tumbler",
            nameZh = "Sky 陶瓷内胆保温杯",
            category = "drinkware", categoryLabel = "ຈອກ ແລະ ກະຕຸກນ້ຳ",
            price = 280000L, originalPrice = 330000L, discountPercent = 15, buyOneGetOne = true,
            soldCount = 1640, stock = 36,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ຊື້ 1 ແຖມ 1 + ຫຼຸດ 15%",
            image = "prod_ceramic_tumbler", storeId = "st-08",
            description = "ກະຕຸກນ້ຳສະແຕນເລດເຄືອບເຊຣາມິກດ້ານໃນ ບໍ່ຖິ້ມກິ່ນໂລຫະ ເກັບຄວາມເຢັນໄດ້ດົນ 18 ຊົ່ວໂມງ",
            specs = "ສະແຕນເລດ 304 · ຝາກັນຮົ່ວ 360°",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("drinkware")
        ),
        Product(
            id = "ms-aud-003", sku = "MS-AUD-003",
            name = "ຫູຟັງໄຮ້ສາຍຕັດສຽງລົບກວນ AirCloud Studio",
            nameTh = "หูฟังไร้สายตัดเสียงรบกวน AirCloud Studio",
            nameEn = "AirCloud Wireless ANC Headphones",
            nameZh = "AirCloud 主动降噪无线耳机",
            category = "audio-tech", categoryLabel = "ສຽງ ແລະ ໂຕະເຮັດວຽກ",
            price = 780000L, originalPrice = 975000L, discountPercent = 20, buyOneGetOne = false,
            soldCount = 1580, stock = 22,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ສິນຄ້າຂາຍດີອັນດັບ 1 · ຫຼຸດ 20%",
            image = "prod_sky_headphones", storeId = "st-06",
            description = "ຫູຟັງຄອບຫູໄຮ້ສາຍ Bluetooth 5.3 ນ້ຳໜັກເບົາ ແບັດເຕີຣີໃຊ້ງານຕໍ່ເນື່ອງ 40 ຊົ່ວໂມງ",
            specs = "Bluetooth 5.3 · ANC 38dB · ແບັດ 40 ຊມ.",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("audio-tech")
        ),
        Product(
            id = "ms-bag-004", sku = "MS-BAG-004",
            name = "ກະເປົາຜ້າແຄນວາສອໍແກນິກ Daily Tote",
            nameTh = "กระเป๋าผ้าแคนวาสออร์แกนิก Daily Tote",
            nameEn = "Structured Organic Canvas Tote",
            nameZh = "Daily 有机帆布托特包",
            category = "bags", categoryLabel = "ກະເປົາ ແລະ ຈັດລະບຽບ",
            price = 340000L, originalPrice = 400000L, discountPercent = 15, buyOneGetOne = false,
            soldCount = 1420, stock = 32,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ຂາຍດີສຸດໆ · ຫຼຸດ 15%",
            image = "prod_canvas_tote", storeId = "st-07",
            description = "ກະເປົາຜ້າຝ້າຍແຄນວາສທໍໜາ 16 ອອນຊ໌ ຕັ້ງຊົງງາມ ມີຊ່ອງໃສ່ Laptop ແລະ ຊ່ອງແຍກກະຕຸກນ້ຳ",
            specs = "ຜ້າແຄນວາສ 16 oz · ຊິບປິດປາກກະເປົາ",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("bags")
        ),
        Product(
            id = "ms-hom-005", sku = "MS-HOM-005",
            name = "ເຄື່ອງພົ່ນອະໂຣມ່າແກ້ວຝ້າເຊຣາມິກ Pure Mist",
            nameTh = "เครื่องพ่นอโรม่าแก้วฝ้าเซรามิก Pure Mist",
            nameEn = "Frosted Ceramic Aroma Diffuser",
            nameZh = "Pure Mist 磨砂陶瓷香薰机",
            category = "home-living", categoryLabel = "ເຄື່ອງໃຊ້ & ຕົກແຕ່ງເຮືອນ",
            price = 430000L, originalPrice = 540000L, discountPercent = 20, buyOneGetOne = false,
            soldCount = 1310, stock = 25,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ຫຼຸດ 20% + ແຖມນ້ຳມັນຫອມລະເຫີຍ",
            image = "prod_aroma_diffuser", storeId = "st-03",
            description = "ເຄື່ອງພົ່ນໄອນ້ຳອະໂຣມ່າລະບົບອັລຕຣາໂຊນິກສຽງງຽບພິເສດ ຕັ້ງເວລາປິດອັດຕະໂນມັດໄດ້",
            specs = "ສຽງງຽບ < 25dB · ຕັດໄຟເມື່ອນ້ຳໝົດ",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("home-living")
        ),
        Product(
            id = "ms-clt-006", sku = "MS-CLT-006",
            name = "ເສື້ອຮູດແຂນຍາວຜ້າໜານຸ່ມ AirCloud Hoodie",
            nameTh = "เสื้อฮู้ดแขนยาวผ้านุ่ม AirCloud Hoodie",
            nameEn = "AirCloud Heavyweight Pullover Hoodie",
            nameZh = "AirCloud 重磅连帽卫衣",
            category = "clothing", categoryLabel = "ເສື້ອຜ້າ ແລະ ແຟຊັນ",
            price = 360000L, originalPrice = 425000L, discountPercent = 15, buyOneGetOne = false,
            soldCount = 1320, stock = 30,
            collectionTags = listOf("promotion", "best-seller"),
            promotion = "ຫຼຸດ 15% · ຜ້ານຸ່ມອຸ່ນສະບາຍ",
            image = "prod_sky_hoodie", storeId = "st-02",
            description = "ເສື້ອຮູດແຂນຍາວຊົງ Oversize ມິນິມອລ ດ້ານໃນບຸສຳລີນຸ່ມ ພ້ອມຖົງກະເປົາໜ້າ ແລະ ໝວກປັບສາຍ",
            specs = "French Terry 380gsm · ຕັດຫຍິບປານີດ",
            variants = listOf(COLOR_SKY, COLOR_BLACK, COLOR_WHITE, COLOR_MINT),
            sizes = defaultSizesFor("clothing")
        ),
        Product(
            id = "ms-aud-007", sku = "MS-AUD-007",
            name = "ໂຄມໄຟຕັ້ງໂຕະມິນິມອລ Azure Desk Lamp",
            nameTh = "โคมไฟตั้งโต๊ะมินิมอล Azure Desk Lamp",
            nameEn = "Minimalist Cordless Desk Lamp",
            nameZh = "Azure 极简无线护眼台灯",
            category = "audio-tech", categoryLabel = "ສຽງ ແລະ ໂຕະເຮັດວຽກ",
            price = 410000L, originalPrice = 510000L, discountPercent = 20, buyOneGetOne = false,
            soldCount = 940, stock = 21,
            collectionTags = listOf("promotion", "best-seller", "new-arrival"),
            promotion = "ໂປຣຫຼຸດ 20% · ຖະໜອມສາຍຕາ CRI≥95",
            image = "prod_desk_lamp", storeId = "st-04",
            description = "ໂຄມໄຟ LED ອະລູມິນຽມປັບອົງສາໄດ້ 180 ອົງສາ ໃຫ້ແສງນຸ່ມນວນບໍ່ກະພິບ",
            specs = "CRI ≥ 95 · 3000K–4500K · ແບັດ 2400mAh",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("audio-tech")
        ),
        Product(
            id = "ms-bag-008", sku = "MS-BAG-008",
            name = "ເຊັດກະເປົາຈັດລະບຽບ ແລະ ຊອງບັດ Quilted Sky",
            nameTh = "เซตกระเป๋าจัดระเบียบ Quilted Sky",
            nameEn = "Quilted Travel Pouch & Cardholder Set",
            nameZh = "Quilted 旅行收纳袋卡包套装",
            category = "bags", categoryLabel = "ກະເປົາ ແລະ ຈັດລະບຽບ",
            price = 240000L, originalPrice = 285000L, discountPercent = 15, buyOneGetOne = true,
            soldCount = 990, stock = 44,
            collectionTags = listOf("promotion", "trending", "best-seller"),
            promotion = "ຊື້ 1 ແຖມ 1 · ໄດ້ຄົບ 2 ເຊັດ",
            image = "prod_linen_pouch", storeId = "st-05",
            description = "ເຊັດຄູ່ກະເປົາຈັດລະບຽບແບບບຸນວມນຸ່ມພ້ອມຊອງໃສ່ບັດ ຜິວກັນນ້ຳ",
            specs = "ບຸນວມກັນກະແທກ · ຊິບທອງເຫຼືອງ",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("bags")
        ),
        Product(
            id = "ms-clt-009", sku = "MS-CLT-009",
            name = "ເສື້ອຢືດຊົງ Oversize ສະໄຕລ໌ມິນິມອລ",
            nameTh = "เสื้อยืดทรง Oversize สไตล์มินิมอล",
            nameEn = "Minimal Drop-Shoulder Oversize Tee",
            nameZh = "极简落肩宽松T恤",
            category = "clothing", categoryLabel = "ເສື້ອຜ້າ ແລະ ແຟຊັນ",
            price = 210000L, originalPrice = null, discountPercent = null, buyOneGetOne = true,
            soldCount = 1450, stock = 40,
            collectionTags = listOf("promotion", "trending", "new-arrival"),
            promotion = "ຊື້ 1 ແຖມ 1 · ຄຸ້ມສຸດໆ",
            image = "prod_sky_tshirt", storeId = "st-01",
            description = "ເສື້ອຢືດບ່າຕົກຊົງຫຼວມສະບາຍ ຜ້າຢູ່ຊົງງາມ ບໍ່ຕ້ອງລີດ",
            specs = "Heavy Cotton 240gsm · ບໍ່ຍືດຍ້ວຍ",
            variants = listOf(COLOR_BLACK, COLOR_SKY, COLOR_WHITE, COLOR_RED),
            sizes = defaultSizesFor("clothing")
        ),
        Product(
            id = "ms-drk-010", sku = "MS-DRK-010",
            name = "ຈອກກາເຟເກັບຄວາມເຢັນ Minimal Matte Cup",
            nameTh = "แก้วกาแฟเก็บความเย็น Minimal Matte Cup",
            nameEn = "Minimal Matte Coffee Tumbler",
            nameZh = "极简磨砂冰咖啡杯",
            category = "drinkware", categoryLabel = "ຈອກ ແລະ ກະຕຸກນ້ຳ",
            price = 245000L, originalPrice = 275000L, discountPercent = 10, buyOneGetOne = false,
            soldCount = 980, stock = 42,
            collectionTags = listOf("promotion", "best-seller"),
            promotion = "ສິນຄ້າຂາຍດີ · ຫຼຸດ 10%",
            image = "prod_ceramic_tumbler", storeId = "st-08",
            description = "ຈອກກາເຟດີໄຊນ໌ມິນິມອລ ຈັບຖະໜັດມື ພໍດີຊ່ອງວາງແກ້ວໃນລົດຍົນ",
            specs = "ສອງຊັ້ນສູນຍາກາດ · BPA Free",
            variants = listOf(COLOR_WHITE, COLOR_SKY, COLOR_BLACK, COLOR_MINT),
            sizes = defaultSizesFor("drinkware")
        ),
        Product(
            id = "ms-hom-011", sku = "MS-HOM-011",
            name = "ໂຄມໄຟຫົວຕຽງສຳຜັດປັບແສງ Soft Glow Lamp",
            nameTh = "โคมไฟหัวเตียงสัมผัสปรับแสง Soft Glow Lamp",
            nameEn = "Soft Glow Touch Bedside Lamp",
            nameZh = "柔光触控床头小夜灯",
            category = "home-living", categoryLabel = "ເຄື່ອງໃຊ້ & ຕົກແຕ່ງເຮືອນ",
            price = 315000L, originalPrice = 370000L, discountPercent = 15, buyOneGetOne = false,
            soldCount = 1020, stock = 34,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ຂາຍດີ · ແສງອຸ່ນຊ່ວຍໃຫ້ຫຼັບສະບາຍ",
            image = "prod_desk_lamp", storeId = "st-03",
            description = "ໂຄມໄຟຫົວຕຽງສຳຜັດປັບຄວາມສະຫວ່າງໄດ້ 3 ລະດັບ ແບັດສາກ Type-C ພົກພາໄດ້",
            specs = "ແສງ 3000K ອ່ອນໂຍນ · ແບັດ 20 ຊມ.",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("home-living")
        ),
        Product(
            id = "ms-clt-012", sku = "MS-CLT-012",
            name = "ເສື້ອແຈັກເກັດມີຮູດກັນລົມ Urban Wind Hoodie",
            nameTh = "เสื้อแจ็คเก็ตมีฮู้ดกันลม Urban Wind Hoodie",
            nameEn = "Urban Light Windbreaker Hoodie",
            nameZh = "城市防风连帽外套",
            category = "clothing", categoryLabel = "ເສື້ອຜ້າ ແລະ ແຟຊັນ",
            price = 410000L, originalPrice = 545000L, discountPercent = 25, buyOneGetOne = false,
            soldCount = 960, stock = 22,
            collectionTags = listOf("promotion", "trending", "new-arrival"),
            promotion = "ໂປຣຫຼຸດແຮງ 25%",
            image = "prod_sky_hoodie", storeId = "st-02",
            description = "ເສື້ອແຈັກເກັດກັນລົມ ແລະ ລະອອງຝົນເບົາໆ ພັບເກັບງ່າຍ ໃສ່ຂີ່ລົດ ຫຼື ອອກກຳລັງກາຍ",
            specs = "Water-Resistant Shell · ນ້ຳໜັກເບົາ",
            variants = listOf(COLOR_SKY, COLOR_BLACK, COLOR_RED, COLOR_MINT),
            sizes = defaultSizesFor("clothing")
        ),
        Product(
            id = "ms-bag-013", sku = "MS-BAG-013",
            name = "ກະເປົາເປ້ມິນິມອລໄປຮຽນ-ເຮັດວຽກ Cloud Backpack",
            nameTh = "กระเป๋าเป้มินิมอล Cloud Backpack",
            nameEn = "Cloud Minimalist Laptop Backpack",
            nameZh = "Cloud 极简电脑双肩包",
            category = "bags", categoryLabel = "ກະເປົາ ແລະ ຈັດລະບຽບ",
            price = 560000L, originalPrice = 700000L, discountPercent = 20, buyOneGetOne = false,
            soldCount = 1100, stock = 17,
            collectionTags = listOf("promotion", "best-seller", "new-arrival"),
            promotion = "ໂປຣຫຼຸດ 20% · ບຸກັນກະແທກ Laptop",
            image = "prod_canvas_tote", storeId = "st-07",
            description = "ກະເປົາເປ້ຊົງມົນມິນິມອລ ບຸຟອງນ້ຳຫຼັງລະບາຍອາກາດ ຊ່ອງຫຼັກກວ້າງ",
            specs = "ກັນລະອອງນ້ຳ · ນ້ຳໜັກເບົາ 580g",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("bags")
        ),
        Product(
            id = "ms-aud-014", sku = "MS-AUD-014",
            name = "ຫູຟັງອິນເອຍໄຮ້ສາຍ CloudBuds Pro",
            nameTh = "หูฟังอินเอียร์ไร้สาย CloudBuds Pro",
            nameEn = "CloudBuds Pro TWS Earbuds",
            nameZh = "CloudBuds Pro 真无线耳机",
            category = "audio-tech", categoryLabel = "ສຽງ ແລະ ໂຕະເຮັດວຽກ",
            price = 490000L, originalPrice = null, discountPercent = null, buyOneGetOne = true,
            soldCount = 1340, stock = 40,
            collectionTags = listOf("promotion", "best-seller", "trending"),
            promotion = "ຊື້ 1 ແຖມ 1 · ຄຸ້ມເກີນຄາດ",
            image = "prod_sky_headphones", storeId = "st-06",
            description = "ຫູຟັງ True Wireless ນ້ຳໜັກເບົາໃສ່ສະບາຍຫູ ຕັດສຽງລົມໃນລະຫວ່າງສົນທະນາ",
            specs = "USB-C Fast Charge · ແບັດລວມ 30 ຊມ.",
            variants = listOf(COLOR_WHITE, COLOR_SKY, COLOR_BLACK, COLOR_MINT),
            sizes = defaultSizesFor("audio-tech")
        ),
        Product(
            id = "ms-hom-015", sku = "MS-HOM-015",
            name = "ທຽນຫອມໄຂຖົ່ວເຫຼືອງກິ່ນ Sea Breeze",
            nameTh = "เทียนหอมไขถั่วเหลืองกลิ่น Sea Breeze",
            nameEn = "Soy Wax Scented Candle Jar",
            nameZh = "海风天然大豆蜡香薰蜡烛",
            category = "home-living", categoryLabel = "ເຄື່ອງໃຊ້ & ຕົກແຕ່ງເຮືອນ",
            price = 185000L, originalPrice = null, discountPercent = null, buyOneGetOne = true,
            soldCount = 950, stock = 40,
            collectionTags = listOf("promotion", "trending", "best-seller"),
            promotion = "ຊື້ 1 ແຖມ 1 · ກິ່ນຫອມຜ່ອນຄາຍ",
            image = "prod_aroma_diffuser", storeId = "st-05",
            description = "ທຽນຫອມທຳມະຊາດ 100% ຈາກໄຂຖົ່ວເຫຼືອງ ປອດຄວັນດຳ ຊ່ວຍໃຫ້ຜ່ອນຄາຍ",
            specs = "ຈູດໄດ້ດົນ 35 ຊົ່ວໂມງ · ແກ້ວຝາໄມ້",
            variants = DEFAULT_VARIANTS, sizes = defaultSizesFor("home-living")
        ),
        Product(
            id = "ms-drk-016", sku = "MS-DRK-016",
            name = "ເຊັດກະຕຸກນ້ຳຄູ່ຮັກ Duo Pastel Flask",
            nameTh = "เซตกระติกน้ำคู่รัก Duo Pastel Flask",
            nameEn = "Duo Pastel Vacuum Flask",
            nameZh = "马卡龙情侣保温杯套装",
            category = "drinkware", categoryLabel = "ຈອກ ແລະ ກະຕຸກນ້ຳ",
            price = 390000L, originalPrice = 520000L, discountPercent = 25, buyOneGetOne = true,
            soldCount = 1120, stock = 20,
            collectionTags = listOf("promotion", "best-seller", "new-arrival"),
            promotion = "ຊື້ 1 ແຖມ 1 · ໄດ້ຄົບຄູ່ 2 ໃບ",
            image = "prod_ceramic_tumbler", storeId = "st-08",
            description = "ຊຸດກະຕຸກນ້ຳເກັບຄວາມເຢັນ-ຮ້ອນ ມາພ້ອມປອກຊິລິໂຄນກັນຮອຍຂີດຂ່ວນ",
            specs = "ຊຸດ 2 ໃບຄຸ້ມສຸດ · ຖົງຜ້າພົກພາ",
            variants = listOf(COLOR_SKY, COLOR_MINT, COLOR_WHITE, COLOR_RED),
            sizes = defaultSizesFor("drinkware")
        )
    )
}
