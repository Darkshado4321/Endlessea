package dev.endlesssea.player.shaders

import com.google.common.truth.Truth.assertThat
import java.io.File
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class UserShaderStoreTest {

    @get:Rule val temp = TemporaryFolder()

    private fun store() = UserShaderStore(temp.newFolder("shaders_${System.nanoTime()}"))

    private val valide = """
        //!HOOK MAIN
        //!BIND HOOKED
        //!DESC Mon shader
        vec4 hook() { return HOOKED_tex(HOOKED_pos); }
    """.trimIndent()

    @Test
    fun `un shader valide est importe avec son libelle et son nombre de passes`() {
        val r = store().import("mon_shader.glsl", valide)
        assertThat(r).isInstanceOf(UserShaderStore.ImportResult.Ok::class.java)
        val e = (r as UserShaderStore.ImportResult.Ok).entry
        assertThat(e.label).isEqualTo("Mon shader")
        assertThat(e.passes).isEqualTo(1)
        assertThat(e.usable).isTrue()
    }

    @Test
    fun `un fichier sans fonction hook est refuse avec une raison`() {
        // Le refus doit expliquer. Accepter ce fichier le ferait apparaître
        // comme actif dans la liste tout en ne faisant rien — exactement le
        // silence que tout ce travail cherche à supprimer.
        val r = store().import("rien.glsl", "// juste un commentaire\nvoid autre() {}")
        assertThat(r).isInstanceOf(UserShaderStore.ImportResult.Rejected::class.java)
        val reason = (r as UserShaderStore.ImportResult.Rejected).reason
        assertThat(reason).contains("hook")
    }

    @Test
    fun `un fichier vide est refuse`() {
        assertThat(store().import("vide.glsl", ""))
            .isInstanceOf(UserShaderStore.ImportResult.Rejected::class.java)
    }

    @Test
    fun `un fichier trop gros est refuse en annoncant la limite`() {
        val gros = valide + "\n" + "// " + "x".repeat(UserShaderStore.MAX_BYTES.toInt())
        val r = store().import("gros.glsl", gros)
        assertThat(r).isInstanceOf(UserShaderStore.ImportResult.Rejected::class.java)
        assertThat((r as UserShaderStore.ImportResult.Rejected).reason).contains("Ko")
    }

    @Test
    fun `un nom de fichier ne peut pas sortir du dossier`() {
        // Le nom vient d'un sélecteur de fichiers, donc de l'extérieur.
        // Seul le dernier segment survit, dans les deux conventions de
        // separateur : c'est ce qui rend la concatenation de chemin sure.
        assertThat(UserShaderStore.safeName("../../etc/passwd")).isEqualTo("passwd")
        assertThat(UserShaderStore.safeName("/absolu/x.glsl")).isEqualTo("x.glsl")
        assertThat(UserShaderStore.safeName("..\\..\\windows\\x")).isEqualTo("x")
        // Un nom deja sain traverse la fonction sans changer : sinon `read`
        // et `delete`, qui comparent le nom a sa forme sure, rejetteraient
        // des fichiers legitimes.
        assertThat(UserShaderStore.safeName("mon-shader_2.glsl")).isEqualTo("mon-shader_2.glsl")
        assertThat(UserShaderStore.safeName("")).isEqualTo("shader.glsl")
        assertThat(UserShaderStore.safeName("...")).isEqualTo("shader.glsl")
    }

    @Test
    fun `un import reste dans le dossier meme avec un nom hostile`() {
        val dir = temp.newFolder("confine")
        val s = UserShaderStore(dir)
        val r = s.import("../../evade.glsl", valide)
        assertThat(r).isInstanceOf(UserShaderStore.ImportResult.Ok::class.java)
        val produced = dir.listFiles()!!.map { it.name }
        assertThat(produced).hasSize(1)
        assertThat(File(dir.parentFile, "evade.glsl").exists()).isFalse()
    }

    @Test
    fun `une extension manquante est ajoutee`() {
        assertThat(UserShaderStore.withExtension("shader")).isEqualTo("shader.glsl")
        assertThat(UserShaderStore.withExtension("a.glsl")).isEqualTo("a.glsl")
        assertThat(UserShaderStore.withExtension("a.hook")).isEqualTo("a.hook")
        assertThat(UserShaderStore.withExtension("a.HOOK")).isEqualTo("a.HOOK")
    }

    @Test
    fun `la liste relit les fichiers et reste triee`() {
        val s = store()
        s.import("zeta.glsl", valide)
        s.import("alpha.glsl", valide)
        assertThat(s.list().map { it.fileName }).containsExactly("alpha.glsl", "zeta.glsl").inOrder()
    }

    @Test
    fun `lire puis supprimer fonctionne et ignore un identifiant hostile`() {
        val s = store()
        s.import("a.glsl", valide)
        assertThat(s.read("user:a.glsl")).contains("hook")
        assertThat(s.read("user:../a.glsl")).isNull()
        assertThat(s.delete("user:../a.glsl")).isFalse()
        assertThat(s.delete("user:a.glsl")).isTrue()
        assertThat(s.list()).isEmpty()
    }

    @Test
    fun `un shader multi passes importe est compte correctement`() {
        val multi = """
            //!HOOK MAIN
            //!BIND HOOKED
            //!SAVE ETAPE
            //!WIDTH HOOKED.w 2 *
            //!DESC Etape une
            vec4 hook() { return HOOKED_tex(HOOKED_pos); }

            //!HOOK MAIN
            //!BIND ETAPE
            //!DESC Etape deux
            vec4 hook() { return ETAPE_tex(ETAPE_pos); }
        """.trimIndent()
        val r = store().import("multi.glsl", multi) as UserShaderStore.ImportResult.Ok
        assertThat(r.entry.passes).isEqualTo(2)
        assertThat(r.entry.label).isEqualTo("Etape une")
    }
}
