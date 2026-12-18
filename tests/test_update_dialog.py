"""Static layout contract; actual Android rendering needs a device test."""
from pathlib import Path
import unittest

class UpdateDialogContract(unittest.TestCase):
    def test_single_scrollable_dialog(self):
        code=(Path(__file__).resolve().parents[1]/"app/src/main/java/me/ailinux/adventure/GithubUpdater.java").read_text()
        self.assertEqual(code.count("new AlertDialog.Builder("),1)
        self.assertIn("if(activeDialog!=null){activeDialog.dismiss();activeDialog=null;}",code)
        self.assertIn("scroll.addView(body,",code)
        self.assertIn(".setTitle(title).setView(scroll)",code)
        self.assertIn("builder.setPositiveButton(positive,",code)
        self.assertIn("builder.setNegativeButton(negative,null)",code)
        self.assertIn("if(activeDialog==dialog)activeDialog=null",code)
        self.assertIn("d.dismiss();",code)
        self.assertIn('notice("Update failed",safeError(e))',code)
        self.assertIn("if(busy||!alive()||activeDialog!=null)return;",code)
        self.assertNotIn(".setMessage(",code)

    def test_automatic_check_stays_opt_in_and_never_installs(self):
        root=Path(__file__).resolve().parents[1]/"app/src/main/java/me/ailinux/adventure"
        updater=(root/"GithubUpdater.java").read_text()
        activity=(root/"MainActivity.java").read_text()
        auto=updater.split("if(automatic){",1)[1].split("if(!info.newer(current))",1)[0]
        self.assertIn('if(info.newer(current) && activity.hasWindowFocus())',auto)
        self.assertIn("return; // Foreground metadata check only",auto)
        self.assertNotIn("download(info)",auto)
        self.assertNotIn("install()",auto)
        self.assertIn("preferences.getBoolean(UpdateCheckPolicy.ENABLED,false)",updater)
        self.assertIn("putLong(UpdateCheckPolicy.LAST_ATTEMPT,now).apply();\n        check(true);",updater)
        self.assertIn("putBoolean(UpdateCheckPolicy.ENABLED,autoUpdates.isChecked())",activity)
        self.assertIn("updater.checkOnResume(",activity)
        self.assertIn('smallButton("Check for updates", v -> updater.check())',activity)
        self.assertIn('"Cancel","Download",()->download(info)',updater)
        self.assertIn('"Later","Install",()->install()',updater)
        self.assertIn('if(!automatic)notice("Update check"',updater)

if __name__=="__main__":
    unittest.main()
