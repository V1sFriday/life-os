package cn.lifeos.app

data class CategorySwatch(val name: String, val color: Long)

/** Choices only: existing categories keep their stored ARGB value. */
val categoryPalette = listOf(
    CategorySwatch("草绿",0xff8bad86), CategorySwatch("青灰",0xff86aaa0),
    CategorySwatch("雾紫",0xffb7adc5), CategorySwatch("苔绿",0xffa3b77b),
    CategorySwatch("蓝灰",0xffa6b6bc), CategorySwatch("暖杏",0xffceae8b),
    CategorySwatch("石灰",0xffb8b6a8), CategorySwatch("深海",0xff66849a),
    CategorySwatch("晴蓝",0xff8ca5c7), CategorySwatch("湖蓝",0xff79b4ca),
    CategorySwatch("松青",0xff5d998f), CategorySwatch("竹青",0xff94b2a3),
    CategorySwatch("蜜桃",0xffd5a495), CategorySwatch("珊瑚",0xffca8e87),
    CategorySwatch("藕粉",0xffc89eb3), CategorySwatch("葡萄",0xffa391b7),
    CategorySwatch("暖金",0xffc6b071), CategorySwatch("赤陶",0xffb88974)
)
