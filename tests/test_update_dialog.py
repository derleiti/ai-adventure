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

if __name__=="__main__":
    unittest.main()
