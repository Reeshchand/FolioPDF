# Folio PDF

Create, edit, combine and summarize PDFs offline. The desktop edition runs from a single HTML file with its fonts, PDF engine and English OCR data included.

## Open on desktop

Download the repository as a ZIP, extract it and open **FolioPDF.html** in Chrome or Edge. No installation, account or API key is needed. Save your work before closing the tab.

1. Choose PDFs or images, or start with a blank page.
2. Open the page grid to reorder, rotate, duplicate or delete pages. Use the toolbar to add text, highlights, drawings or a handwritten signature.
3. Select **Download PDF** to save your document. Leave the page selection blank for all pages or enter a range such as `1-3, 5`.

**Tools** can split a PDF, export JPGs, compress pages, add page numbers or watermarks, flatten edits and extract text. **Summary** selects sentences from the document and links them to the source pages. Check the original when using OCR, especially for tables, equations and handwriting.

## Document handling

- Use trusted, unlocked PDFs. Import up to 64 files or 80 MB per batch, with a maximum of 2,000 PDF pages per workspace. Large scans may exhaust memory.
- Keep the originals. Covering text does not guarantee secure redaction. A drawn signature is a visual mark. Editing can affect forms, links, bookmarks or digital signatures.
- Flattening and compression turn pages into images. Compression can increase file size. Merged files may retain active content. Exports have no added encryption.

See [third-party notices](THIRD_PARTY_NOTICES.txt) or open **Help → Open-source notices** in the app.

## Build for Android

Use JDK 17, Gradle 8.11.1 and the Android SDK with platform 36. Point `ANDROID_HOME` at the SDK and run the following from the project root. The first build needs access to Gradle dependencies.

```sh
cd android
gradle :app:assembleDebug
```

The debug APK is written to `android/app/build/outputs/apk/debug/app-debug.apk`. Use Android 10 or newer with an up-to-date System WebView. The build packages the desktop HTML as an app asset and removes the desktop helper connection from its content policy.

Android uses the system document picker and requests neither Internet nor broad storage permissions. The app requests screenshot blocking and limits individual exports to 80 MB. Save before leaving the app. There is no background autosave.

Keep signing keys private. A debug build cannot replace an installation signed with another key. Back up any exported files before switching installations.
