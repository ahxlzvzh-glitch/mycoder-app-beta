package ir.mycoder.app.domain.model

/**
 * Starter workspaces for the کارگاه tab. The old build shipped HTML scaffolds (web apps,
 * index.html games). Since HTML was removed from this project, the scaffolds are now
 * native/backend oriented.
 */
object Scaffolds {

    val all: List<Scaffold> = listOf(
        Scaffold(
            key = "python",
            title = "سرویس پایتون",
            files = mapOf(
                "README.md" to "# Python service\n\npython3 -m venv .venv && .venv/bin/pip install -r requirements.txt\n",
                "requirements.txt" to "fastapi\nuvicorn\n",
                "app/main.py" to """
                    |from fastapi import FastAPI
                    |
                    |app = FastAPI()
                    |
                    |@app.get("/health")
                    |def health():
                    |    return {"ok": True}
                    """.trimMargin() + "\n",
                "TODO.md" to "- [ ] endpoint ها را تعریف کن\n- [ ] تست بنویس\n",
            ),
        ),
        Scaffold(
            key = "kotlin",
            title = "پروژهٔ کاتلین",
            files = mapOf(
                "README.md" to "# Kotlin starter\n\n./gradlew build\n",
                "src/main/kotlin/Main.kt" to """
                    |fun main() {
                    |    println("hello from MyCoder")
                    |}
                    """.trimMargin() + "\n",
                "TODO.md" to "- [ ] ماژول‌ها\n- [ ] تست\n",
            ),
        ),
        Scaffold(
            key = "agent",
            title = "ورک‌اسپیس Agent",
            files = mapOf(
                "AGENTS.md" to """
                    |# MyCoder Code Agent
                    |
                    |- PHASE: map plan edit run verify done
                    |- Tools: read_file list_dir find_files grep write_file edit_file delete_file shell browser
                    |- Plan mode never mutates the workspace.
                    """.trimMargin() + "\n",
                "TODO.md" to "- [ ] تعریف تسک\n- [ ] map فایل‌ها\n- [ ] پیاده‌سازی\n- [ ] verify\n",
                "README.md" to "# Agent workspace\n",
            ),
        ),
        Scaffold(
            key = "docs",
            title = "مستندات",
            files = mapOf(
                "README.md" to "# مستندات پروژه\n",
                "docs/design.md" to "# طراحی\n\n## هدف\n\n## تصمیم‌ها\n\n## ریسک‌ها\n",
            ),
        ),
    )

    fun byKey(key: String): Scaffold? = all.firstOrNull { it.key == key }
}
