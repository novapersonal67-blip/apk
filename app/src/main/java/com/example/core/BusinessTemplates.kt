package com.example.core

data class BusinessCategoryTemplate(
    val id: String,
    val label: String,
    val defaultUnits: List<String>,
    val defaultCategories: List<String>,
    val enabledModules: List<String>
)

object BusinessTemplates {
    val allCategories: List<BusinessCategoryTemplate> = listOf(
        BusinessCategoryTemplate(
            id = "General Store",
            label = "General Store",
            defaultUnits = listOf("pc", "pkt", "kg", "ltr", "box", "dz"),
            defaultCategories = listOf("Beverages", "Snacks", "Household", "Personal Care", "Grocery"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS")
        ),
        BusinessCategoryTemplate(
            id = "Grocery",
            label = "Grocery / Kiryana",
            defaultUnits = listOf("kg", "gm", "ltr", "ml", "pkt", "bag", "pc"),
            defaultCategories = listOf("Flour & Grain", "Oil & Ghee", "Spices", "Dairy", "Beverages"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "WEIGHT_BILLING", "EXPIRY")
        ),
        BusinessCategoryTemplate(
            id = "Garments",
            label = "Garments",
            defaultUnits = listOf("pc", "suit", "set", "box"),
            defaultCategories = listOf("Men", "Women", "Kids", "Unstitched", "Accessories"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "VARIANTS")
        ),
        BusinessCategoryTemplate(
            id = "Shoes",
            label = "Shoes & Footwear",
            defaultUnits = listOf("pair", "box", "pc"),
            defaultCategories = listOf("Formal", "Casual", "Sports", "Sandals", "Kids"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "VARIANTS")
        ),
        BusinessCategoryTemplate(
            id = "Perfume and Cosmetics",
            label = "Perfume & Cosmetics",
            defaultUnits = listOf("pc", "ml", "bottle", "box", "set"),
            defaultCategories = listOf("Perfumes", "Attar", "Body Mist", "Skincare", "Makeup"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "VARIANTS", "WHOLESALE")
        ),
        BusinessCategoryTemplate(
            id = "Mobile and Electronics",
            label = "Mobile & Electronics",
            defaultUnits = listOf("pc", "set", "box"),
            defaultCategories = listOf("Smartphones", "Accessories", "Chargers", "Audio", "Appliances"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "IMEI_WARRANTY")
        ),
        BusinessCategoryTemplate(
            id = "Pharmacy",
            label = "Pharmacy / Medical",
            defaultUnits = listOf("strip", "tab", "box", "bottle", "vial", "pc"),
            defaultCategories = listOf("Tablets", "Syrups", "Injections", "Surgical", "OTC"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "BATCH_EXPIRY")
        ),
        BusinessCategoryTemplate(
            id = "Hardware",
            label = "Hardware & Tools",
            defaultUnits = listOf("pc", "ft", "mtr", "kg", "box", "set"),
            defaultCategories = listOf("Hand Tools", "Power Tools", "Fasteners", "Electrical", "Plumbing"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "WHOLESALE")
        ),
        BusinessCategoryTemplate(
            id = "Sanitary",
            label = "Sanitary & Fittings",
            defaultUnits = listOf("pc", "set", "ft", "box"),
            defaultCategories = listOf("Pipes", "Faucets", "Ceramics", "Accessories"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "WHOLESALE")
        ),
        BusinessCategoryTemplate(
            id = "Paint",
            label = "Paint Store",
            defaultUnits = listOf("ltr", "gallon", "drum", "pc", "kg"),
            defaultCategories = listOf("Emulsion", "Enamel", "Primer", "Brushes & Rollers", "Putty"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "WHOLESALE")
        ),
        BusinessCategoryTemplate(
            id = "Auto Parts",
            label = "Auto Parts",
            defaultUnits = listOf("pc", "set", "ltr", "box"),
            defaultCategories = listOf("Engine", "Brakes", "Oils & Lubes", "Electrical", "Body"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS")
        ),
        BusinessCategoryTemplate(
            id = "Furniture",
            label = "Furniture",
            defaultUnits = listOf("pc", "set", "ft"),
            defaultCategories = listOf("Beds", "Sofas", "Tables", "Chairs", "Wardrobes"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "CUSTOM_ORDERS")
        ),
        BusinessCategoryTemplate(
            id = "Bakery",
            label = "Bakery & Sweets",
            defaultUnits = listOf("pc", "kg", "box", "lb"),
            defaultCategories = listOf("Cakes", "Pastries", "Bread", "Biscuits", "Sweets"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "EXPIRY")
        ),
        BusinessCategoryTemplate(
            id = "Restaurant",
            label = "Restaurant",
            defaultUnits = listOf("plate", "serving", "pc", "ltr"),
            defaultCategories = listOf("Starters", "BBQ", "Karahi", "Fast Food", "Drinks"),
            enabledModules = listOf("POS", "INVENTORY", "EXPENSES", "REPORTS", "TABLES_KOT")
        ),
        BusinessCategoryTemplate(
            id = "Cafe",
            label = "Cafe",
            defaultUnits = listOf("cup", "glass", "pc", "serving"),
            defaultCategories = listOf("Coffee", "Tea", "Shakes", "Desserts", "Snacks"),
            enabledModules = listOf("POS", "INVENTORY", "EXPENSES", "REPORTS", "TABLES_KOT")
        ),
        BusinessCategoryTemplate(
            id = "Wholesale",
            label = "Wholesale / Distribution",
            defaultUnits = listOf("ctn", "box", "dz", "pkt", "kg", "pc"),
            defaultCategories = listOf("FMCG", "Dry Goods", "Beverages", "Bulk Packs"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS", "WHOLESALE")
        ),
        BusinessCategoryTemplate(
            id = "Bookshop",
            label = "Bookshop",
            defaultUnits = listOf("pc", "set", "pkt"),
            defaultCategories = listOf("Textbooks", "Novels", "Kids Books", "Guides"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS")
        ),
        BusinessCategoryTemplate(
            id = "Stationery",
            label = "Stationery",
            defaultUnits = listOf("pc", "pkt", "box", "dz", "rim"),
            defaultCategories = listOf("Pens & Pencils", "Notebooks", "Art Supplies", "Office"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS")
        ),
        BusinessCategoryTemplate(
            id = "Other",
            label = "Other Business",
            defaultUnits = listOf("pc", "box", "kg", "ltr", "set"),
            defaultCategories = listOf("General", "Featured", "Services"),
            enabledModules = listOf("POS", "INVENTORY", "KHATA", "PURCHASES", "EXPENSES", "REPORTS")
        )
    )

    fun forType(type: String): BusinessCategoryTemplate {
        return allCategories.firstOrNull { it.id.equals(type, ignoreCase = true) }
            ?: allCategories.last()
    }
}

data class SubscriptionPlanSpec(
    val id: String,
    val name: String,
    val monthlyPricePkr: Double,
    val yearlyPricePkr: Double,
    val maxProducts: Int,
    val maxStaff: Int,
    val maxBranches: Int,
    val highlights: List<String>
)

object SubscriptionPlans {
    val STARTER = SubscriptionPlanSpec(
        id = "STARTER",
        name = "Starter",
        monthlyPricePkr = 999.0,
        yearlyPricePkr = 9990.0,
        maxProducts = 500,
        maxStaff = 1,
        maxBranches = 1,
        highlights = listOf("Up to 500 products", "1 staff member", "1 branch", "POS, Khata & Basic Reports")
    )
    val PROFESSIONAL = SubscriptionPlanSpec(
        id = "PROFESSIONAL",
        name = "Professional",
        monthlyPricePkr = 1999.0,
        yearlyPricePkr = 19990.0,
        maxProducts = 3000,
        maxStaff = 5,
        maxBranches = 1,
        highlights = listOf("Up to 3,000 products", "5 staff members", "1 branch", "Wholesale, Quotations & Smart Reports")
    )
    val BUSINESS = SubscriptionPlanSpec(
        id = "BUSINESS",
        name = "Business",
        monthlyPricePkr = 3999.0,
        yearlyPricePkr = 39990.0,
        maxProducts = 10000,
        maxStaff = 15,
        maxBranches = 10,
        highlights = listOf("Up to 10,000 products", "15 staff members", "Multiple branches", "Full SaaS Analytics & Priority Support")
    )

    val all = listOf(STARTER, PROFESSIONAL, BUSINESS)

    fun allWithConfig(config: com.example.data.model.PlatformConfig): List<SubscriptionPlanSpec> = listOf(
        STARTER.copy(
            monthlyPricePkr = config.starterMonthly.takeIf { it > 0 } ?: STARTER.monthlyPricePkr,
            yearlyPricePkr = config.starterYearly.takeIf { it > 0 } ?: STARTER.yearlyPricePkr
        ),
        PROFESSIONAL.copy(
            monthlyPricePkr = config.proMonthly.takeIf { it > 0 } ?: PROFESSIONAL.monthlyPricePkr,
            yearlyPricePkr = config.proYearly.takeIf { it > 0 } ?: PROFESSIONAL.yearlyPricePkr
        ),
        BUSINESS.copy(
            monthlyPricePkr = config.businessMonthly.takeIf { it > 0 } ?: BUSINESS.monthlyPricePkr,
            yearlyPricePkr = config.businessYearly.takeIf { it > 0 } ?: BUSINESS.yearlyPricePkr
        )
    )

    fun byId(id: String): SubscriptionPlanSpec {
        return all.firstOrNull { it.id.equals(id, ignoreCase = true) } ?: STARTER
    }

    fun byIdWithConfig(id: String, config: com.example.data.model.PlatformConfig): SubscriptionPlanSpec {
        return allWithConfig(config).firstOrNull { it.id.equals(id, ignoreCase = true) } ?: allWithConfig(config).first()
    }
}
