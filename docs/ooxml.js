(function (root, factory) {
  let core = null;
  if (typeof module === "object" && module.exports) {
    core = require("./core.js");
    module.exports = factory(core);
  }
  if (root) {
    root.AssessmentOOXML = factory(root.AssessmentCore || core);
  }
})(typeof globalThis !== "undefined" ? globalThis : this, function (Core) {
  "use strict";

  const encoder = new TextEncoder();
  const decoder = new TextDecoder("utf-8");

  // ---------- Minimal Pure-JS CRC32 & ZIP Writer/Reader ----------
  const CRC_TABLE = (function () {
    const t = new Uint32Array(256);
    for (let i = 0; i < 256; i++) {
      let c = i;
      for (let k = 0; k < 8; k++) {
        c = (c & 1) ? (0xEDB88320 ^ (c >>> 1)) : (c >>> 1);
      }
      t[i] = c >>> 0;
    }
    return t;
  })();

  function crc32(bytes) {
    let c = 0xFFFFFFFF;
    for (let i = 0; i < bytes.length; i++) {
      c = CRC_TABLE[(c ^ bytes[i]) & 0xFF] ^ (c >>> 8);
    }
    return (c ^ 0xFFFFFFFF) >>> 0;
  }

  function u16(arr, off) {
    return arr[off] | (arr[off + 1] << 8);
  }
  function u32(arr, off) {
    return (arr[off] | (arr[off + 1] << 8) | (arr[off + 2] << 16) | (arr[off + 3] << 24)) >>> 0;
  }
  function writeU16(view, off, val) {
    view.setUint16(off, val & 0xFFFF, true);
  }
  function writeU32(view, off, val) {
    view.setUint32(off, val >>> 0, true);
  }

  /**
   * Builds a standards-compliant ZIP archive (STORE method 0 + UTF-8 flag).
   * Readable natively by Excel, Word, WPS Office, LibreOffice, Google Sheets/Docs.
   */
  function createZip(files) {
    const locals = [];
    const centrals = [];
    let offset = 0;

    for (let i = 0; i < files.length; i++) {
      const nameBytes = encoder.encode(files[i].name);
      const dataBytes = typeof files[i].content === "string"
        ? encoder.encode(files[i].content)
        : files[i].content;
      const crc = crc32(dataBytes);
      const size = dataBytes.length;

      // Local file header (30 bytes + name)
      const lh = new Uint8Array(30 + nameBytes.length);
      const lv = new DataView(lh.buffer);
      writeU32(lv, 0, 0x04034b50);
      writeU16(lv, 4, 20);          // version needed
      writeU16(lv, 6, 0x0800);      // UTF-8 filename flag
      writeU16(lv, 8, 0);           // STORE (no compression)
      writeU16(lv, 10, 0);          // mod time
      writeU16(lv, 12, 0x5421);     // mod date
      writeU32(lv, 14, crc);
      writeU32(lv, 18, size);
      writeU32(lv, 22, size);
      writeU16(lv, 26, nameBytes.length);
      writeU16(lv, 28, 0);
      lh.set(nameBytes, 30);

      locals.push(lh, dataBytes);

      // Central directory header (46 bytes + name)
      const ch = new Uint8Array(46 + nameBytes.length);
      const cv = new DataView(ch.buffer);
      writeU32(cv, 0, 0x02014b50);
      writeU16(cv, 4, 20);
      writeU16(cv, 6, 20);
      writeU16(cv, 8, 0x0800);
      writeU16(cv, 10, 0);
      writeU16(cv, 12, 0);
      writeU16(cv, 14, 0x5421);
      writeU32(cv, 16, crc);
      writeU32(cv, 20, size);
      writeU32(cv, 24, size);
      writeU16(cv, 28, nameBytes.length);
      writeU16(cv, 30, 0);
      writeU16(cv, 32, 0);
      writeU16(cv, 34, 0);
      writeU16(cv, 36, 0);
      writeU32(cv, 38, 0);
      writeU32(cv, 42, offset);
      ch.set(nameBytes, 46);
      centrals.push(ch);

      offset += lh.length + size;
    }

    const cdSize = centrals.reduce(function (a, b) { return a + b.length; }, 0);
    const eocd = new Uint8Array(22);
    const ev = new DataView(eocd.buffer);
    writeU32(ev, 0, 0x06054b50);
    writeU16(ev, 4, 0);
    writeU16(ev, 6, 0);
    writeU16(ev, 8, files.length);
    writeU16(ev, 10, files.length);
    writeU32(ev, 12, cdSize);
    writeU32(ev, 16, offset);
    writeU16(ev, 20, 0);

    const totalLen = offset + cdSize + 22;
    const out = new Uint8Array(totalLen);
    let pos = 0;
    locals.forEach(function (part) { out.set(part, pos); pos += part.length; });
    centrals.forEach(function (part) { out.set(part, pos); pos += part.length; });
    out.set(eocd, pos);
    return out;
  }

  async function inflateRaw(compressed) {
    if (typeof DecompressionStream !== "undefined") {
      const ds = new DecompressionStream("deflate-raw");
      const writer = ds.writable.getWriter();
      writer.write(compressed);
      writer.close();
      const chunks = [];
      const reader = ds.readable.getReader();
      while (true) {
        const res = await reader.read();
        if (res.done) break;
        chunks.push(res.value);
      }
      const total = chunks.reduce(function (a, b) { return a + b.length; }, 0);
      const out = new Uint8Array(total);
      let pos = 0;
      chunks.forEach(function (c) { out.set(c, pos); pos += c.length; });
      return out;
    }
    // Node.js fallback if DecompressionStream missing
    if (typeof require === "function") {
      const zlib = require("zlib");
      return new Uint8Array(zlib.inflateRawSync(compressed));
    }
    throw new Error("DEFLATE decompression is not supported in this browser.");
  }

  /**
   * Reads a ZIP archive (supports STORE method 0 and DEFLATE method 8).
   * Returns a map of lowercase entry path -> Uint8Array.
   */
  async function readZip(input) {
    const bytes = input instanceof Uint8Array ? input : new Uint8Array(input);
    // Find EOCD from end
    let eocdOffset = -1;
    const minOff = Math.max(0, bytes.length - 65558);
    for (let i = bytes.length - 22; i >= minOff; i--) {
      if (u32(bytes, i) === 0x06054b50) {
        eocdOffset = i;
        break;
      }
    }
    if (eocdOffset < 0) throw new Error("Invalid Office file (not a valid ZIP archive).");

    const totalEntries = u16(bytes, eocdOffset + 10);
    let cdOff = u32(bytes, eocdOffset + 16);
    const entries = {};

    for (let i = 0; i < totalEntries; i++) {
      if (u32(bytes, cdOff) !== 0x02014b50) break;
      const method = u16(bytes, cdOff + 10);
      const compSize = u32(bytes, cdOff + 20);
      const nameLen = u16(bytes, cdOff + 28);
      const extraLen = u16(bytes, cdOff + 30);
      const commentLen = u16(bytes, cdOff + 32);
      const localOff = u32(bytes, cdOff + 42);
      const name = decoder.decode(bytes.subarray(cdOff + 46, cdOff + 46 + nameLen));
      cdOff += 46 + nameLen + extraLen + commentLen;

      if (name.endsWith("/")) continue;
      const lhNameLen = u16(bytes, localOff + 26);
      const lhExtraLen = u16(bytes, localOff + 28);
      const dataStart = localOff + 30 + lhNameLen + lhExtraLen;
      const raw = bytes.subarray(dataStart, dataStart + compSize);

      if (method === 0) {
        entries[name.toLowerCase()] = raw;
      } else if (method === 8) {
        entries[name.toLowerCase()] = await inflateRaw(raw);
      }
    }
    return entries;
  }

  // ---------- Lightweight Pure-JS XML Helper ----------
  function parseAttrs(str) {
    const attrs = {};
    const re = /([\w:.-]+)\s*=\s*"([^"]*)"/g;
    let m;
    while ((m = re.exec(str))) {
      attrs[m[1]] = Core.xmlUnescape(m[2]);
    }
    return attrs;
  }

  function localTag(tagName) {
    const idx = tagName.indexOf(":");
    return idx >= 0 ? tagName.slice(idx + 1) : tagName;
  }

  function colLetter(index) {
    let n = index;
    let s = "";
    while (n >= 0) {
      s = String.fromCharCode(65 + (n % 26)) + s;
      n = Math.floor(n / 26) - 1;
    }
    return s;
  }

  function colRefToIndex(ref) {
    let idx = 0;
    for (let i = 0; i < ref.length; i++) {
      const code = ref.charCodeAt(i);
      if (code >= 65 && code <= 90) idx = idx * 26 + (code - 64);
      else if (code >= 97 && code <= 122) idx = idx * 26 + (code - 96);
      else break;
    }
    return Math.max(0, idx - 1);
  }

  // ---------- REAL .XLSX EXPORTER (Official Mark List Format) ----------
  function sanitizeSheetName(raw, fallbackIdx) {
    const cleaned = String(raw || "").replace(/[\\/?*[\]:]/g, " ").trim().slice(0, 28);
    return cleaned || ("Section " + fallbackIdx);
  }

  function xlsxContentTypes(sheetCount) {
    let s = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
      '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
      '<Default Extension="xml" ContentType="application/xml"/>' +
      '<Override PartName="/xl/workbook.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.sheet.main+xml"/>' +
      '<Override PartName="/xl/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.styles+xml"/>';
    for (let i = 1; i <= sheetCount; i++) {
      s += '<Override PartName="/xl/worksheets/sheet' + i + '.xml" ContentType="application/vnd.openxmlformats-officedocument.spreadsheetml.worksheet+xml"/>';
    }
    return s + "</Types>";
  }

  function xlsxRootRels() {
    return '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="xl/workbook.xml"/>' +
      "</Relationships>";
  }

  function xlsxWorkbook(bundles) {
    const sheets = bundles.map(function (b, idx) {
      return '<sheet name="' + Core.xmlEscape(sanitizeSheetName(b.sheetName, idx + 1)) +
        '" sheetId="' + (idx + 1) + '" r:id="rId' + (idx + 1) + '"/>';
    }).join("");
    return '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<workbook xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main" xmlns:r="http://schemas.openxmlformats.org/officeDocument/2006/relationships">' +
      "<sheets>" + sheets + "</sheets></workbook>";
  }

  function xlsxWorkbookRels(sheetCount) {
    let rels = "";
    for (let i = 1; i <= sheetCount; i++) {
      rels += '<Relationship Id="rId' + i + '" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/worksheet" Target="worksheets/sheet' + i + '.xml"/>';
    }
    rels += '<Relationship Id="rId' + (sheetCount + 1) + '" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>';
    return '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' + rels + "</Relationships>";
  }

  /**
   * Styles (xf indices):
   * 0 = plain
   * 1 = school title (bold 13pt centered)
   * 2 = subtitle (bold 11pt centered)
   * 3 = meta left (bold 10pt)
   * 4 = table header (emerald fill, white bold, wrapped, thin border)
   * 5 = cell centered (thin border)
   * 6 = cell left (thin border)
   * 7 = bold total/CA cell centered (thin border, light sage fill)
   * 8 = band high (green tint)
   * 9 = band mid (amber tint)
   * 10 = band low (red tint)
   * 11 = signature line text (left, no border)
   */
  function xlsxStyles() {
    return '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<styleSheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' +
      '<fonts count="5">' +
      '<font><sz val="10"/><name val="Arial"/></font>' +
      '<font><b/><sz val="13"/><color rgb="FF0E5A4C"/><name val="Arial"/></font>' +
      '<font><b/><sz val="11"/><color rgb="FF141E1A"/><name val="Arial"/></font>' +
      '<font><b/><sz val="9"/><color rgb="FFFFFFFF"/><name val="Arial"/></font>' +
      '<font><b/><sz val="10"/><color rgb="FF141E1A"/><name val="Arial"/></font>' +
      '</fonts>' +
      '<fills count="7">' +
      '<fill><patternFill patternType="none"/></fill>' +
      '<fill><patternFill patternType="gray125"/></fill>' +
      '<fill><patternFill patternType="solid"><fgColor rgb="FF0E5A4C"/></patternFill></fill>' +
      '<fill><patternFill patternType="solid"><fgColor rgb="FFEAF0EC"/></patternFill></fill>' +
      '<fill><patternFill patternType="solid"><fgColor rgb="FFD9F3E9"/></patternFill></fill>' +
      '<fill><patternFill patternType="solid"><fgColor rgb="FFFDF2DA"/></patternFill></fill>' +
      '<fill><patternFill patternType="solid"><fgColor rgb="FFFCEAE8"/></patternFill></fill>' +
      '</fills>' +
      '<borders count="2">' +
      '<border><left/><right/><top/><bottom/><diagonal/></border>' +
      '<border><left style="thin"><color rgb="FF222222"/></left><right style="thin"><color rgb="FF222222"/></right><top style="thin"><color rgb="FF222222"/></top><bottom style="thin"><color rgb="FF222222"/></bottom><diagonal/></border>' +
      '</borders>' +
      '<cellStyleXfs count="1"><xf numFmtId="0" fontId="0" fillId="0" borderId="0"/></cellStyleXfs>' +
      '<cellXfs count="12">' +
      '<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0"/>' +
      '<xf numFmtId="0" fontId="1" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="2" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="4" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="3" fillId="2" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center" wrapText="1"/></xf>' +
      '<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="0" fillId="0" borderId="1" xfId="0" applyBorder="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="4" fillId="3" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="4" fillId="4" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="4" fillId="5" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="4" fillId="6" borderId="1" xfId="0" applyFont="1" applyFill="1" applyBorder="1" applyAlignment="1"><alignment horizontal="center" vertical="center"/></xf>' +
      '<xf numFmtId="0" fontId="0" fillId="0" borderId="0" xfId="0" applyFont="1" applyAlignment="1"><alignment horizontal="left" vertical="center"/></xf>' +
      '</cellXfs></styleSheet>';
  }

  function cStr(ref, text, style) {
    return '<c r="' + ref + '" s="' + style + '" t="inlineStr"><is><t xml:space="preserve">' + Core.xmlEscape(text) + "</t></is></c>";
  }
  function cNum(ref, val, style) {
    return '<c r="' + ref + '" s="' + style + '"><v>' + Core.fmt(val) + "</v></c>";
  }
  function cFormula(ref, formula, cached, style) {
    return '<c r="' + ref + '" s="' + style + '"><f>' + formula + "</f><v>" + Core.fmt(cached) + "</v></c>";
  }
  function cEmpty(ref, style) {
    return '<c r="' + ref + '" s="' + style + '"/>';
  }

  function buildOfficialSheetXml(stats, settings) {
    const tw = Core.totalWeight(settings);
    const school = (settings.schoolName || "SCHOOL NAME & CAMPUS").toUpperCase();
    const year = (settings.academicYear || "2026/27 ACADEMIC YEAR").toUpperCase();
    const sem = (settings.semester || "1st SEMESTER").toUpperCase();
    const title = (settings.reportTitle || "CONTINUOUS ASSESSMENT MARK LIST").toUpperCase();
    const subj = settings.subject || "______________";
    const teacher = settings.teacherName || "__________________";
    const dept = settings.deptHeadName || "__________________";
    const director = settings.directorName || "__________________";

    // Total 19 columns: A(NO), B(NAME), C(AGE), D(SEX), E..N(10 CA subs), O(TOTAL CONT), P(MID), Q(FINAL), R(TOTAL), S(REMARK)
    const caCount = Core.CA_SUB_COUNT;
    const cols = [
      '<col min="1" max="1" width="5" customWidth="1"/>',
      '<col min="2" max="2" width="26" customWidth="1"/>',
      '<col min="3" max="3" width="6" customWidth="1"/>',
      '<col min="4" max="4" width="6" customWidth="1"/>',
      '<col min="5" max="' + (4 + caCount) + '" width="4.2" customWidth="1"/>',
      '<col min="15" max="18" width="10.5" customWidth="1"/>',
      '<col min="19" max="19" width="14" customWidth="1"/>'
    ].join("");

    let xml = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<worksheet xmlns="http://schemas.openxmlformats.org/spreadsheetml/2006/main">' +
      "<cols>" + cols + "</cols><sheetData>";

    // Row 1: School & Year
    xml += '<row r="1" ht="24" customHeight="1">' + cStr("A1", school + "   " + year, 1) + "</row>";
    // Row 2: Semester & Title
    xml += '<row r="2" ht="20" customHeight="1">' + cStr("A2", sem + " " + title, 2) + "</row>";
    // Row 3: Subject & Grade/Section
    xml += '<row r="3" ht="18" customHeight="1">' +
      cStr("A3", "SUBJECT: " + subj, 3) +
      cStr("O3", "GRADE AND SECTION: " + stats.sec.name, 3) +
      "</row>";
    // Row 4: Male/Female/Total & Class Summary
    const summaryStr = stats.assessed > 0
      ? "AVG: " + Core.fmtPct(stats.avgPct) + "%  |  HIGH: " + Core.fmt(stats.high) + "  |  LOW: " + Core.fmt(stats.low) +
        "  |  <50%: " + stats.below50 + "  |  50-74.99%: " + stats.midBand + "  |  >=75%: " + stats.above75
      : "No marks entered yet";
    xml += '<row r="4" ht="18" customHeight="1">' +
      cStr("A4", "MALE: " + stats.maleCount + "    FEMALE: " + stats.femaleCount + "    TOTAL: " + stats.totalStudents, 3) +
      cStr("H4", summaryStr, 3) +
      "</row>";

    // Row 5 & 6: Two-row Official Table Header
    xml += '<row r="5" ht="24" customHeight="1">' +
      cStr("A5", "NO.", 4) +
      cStr("B5", "STUDENTS' NAME", 4) +
      cStr("C5", "AGE", 4) +
      cStr("D5", "SEX", 4) +
      cStr("E5", "TYPES OF CONTINUOUS ASSESSMENT", 4);
    for (let c = 5; c < 4 + caCount; c++) xml += cEmpty(colLetter(c) + "5", 4);
    xml += cStr("O5", "TOTAL CONT (" + settings.caWeight + "%)", 4) +
      cStr("P5", "MID (" + settings.midtermWeight + "%)", 4) +
      cStr("Q5", "FINAL (" + settings.finalWeight + "%)", 4) +
      cStr("R5", "TOTAL (" + tw + "%)", 4) +
      cStr("S5", "REMARK", 4) +
      "</row>";

    xml += '<row r="6" ht="18" customHeight="1">' +
      cEmpty("A6", 4) + cEmpty("B6", 4) + cEmpty("C6", 4) + cEmpty("D6", 4);
    for (let k = 0; k < caCount; k++) xml += cStr(colLetter(4 + k) + "6", String(k + 1), 4);
    xml += cEmpty("O6", 4) + cEmpty("P6", 4) + cEmpty("Q6", 4) + cEmpty("R6", 4) + cEmpty("S6", 4) + "</row>";

    // Student rows starting row 7
    const minRows = Math.max(stats.rows.length, 12);
    for (let i = 0; i < minRows; i++) {
      const rNum = 7 + i;
      const row = stats.rows[i];
      xml += '<row r="' + rNum + '" ht="19" customHeight="1">';
      xml += cNum("A" + rNum, i + 1, 5);
      if (row) {
        xml += cStr("B" + rNum, row.student.fullName, 6);
        xml += row.student.age ? cStr("C" + rNum, row.student.age, 5) : cEmpty("C" + rNum, 5);
        xml += row.student.gender ? cStr("D" + rNum, row.student.gender, 5) : cEmpty("D" + rNum, 5);
        for (let k = 0; k < caCount; k++) {
          const v = row.caSubs && row.caSubs[k];
          const ref = colLetter(4 + k) + rNum;
          xml += (v !== null && v !== undefined && v !== "") ? cNum(ref, v, 5) : cEmpty(ref, 5);
        }
        xml += row.ca !== null ? cNum("O" + rNum, row.ca, 7) : cEmpty("O" + rNum, 7);
        xml += row.mid !== null ? cNum("P" + rNum, row.mid, 5) : cEmpty("P" + rNum, 5);
        xml += row.fin !== null ? cNum("Q" + rNum, row.fin, 5) : cEmpty("Q" + rNum, 5);
        const totStyle = row.band === "high" ? 8 : row.band === "mid" ? 9 : row.band === "low" ? 10 : 7;
        xml += row.hasAny ? cFormula("R" + rNum, "SUM(O" + rNum + ":Q" + rNum + ")", row.total, totStyle) : cEmpty("R" + rNum, 7);
        xml += row.remark ? cStr("S" + rNum, row.remark, 6) : cEmpty("S" + rNum, 6);
      } else {
        for (let c = 1; c < 19; c++) xml += cEmpty(colLetter(c) + rNum, 5);
      }
      xml += "</row>";
    }

    // Footer Signature Lines
    const sig1 = 7 + minRows + 1;
    const sig2 = sig1 + 1;
    xml += '<row r="' + sig1 + '" ht="20" customHeight="1">' +
      cStr("A" + sig1, "TEACHER'S NAME: " + teacher + "    SIGN: ______________    DEPT HEAD NAME & SIGN: " + dept + "    DATE: ____________", 11) +
      "</row>";
    xml += '<row r="' + sig2 + '" ht="20" customHeight="1">' +
      cStr("A" + sig2, "Director's Name: " + director + "    Mid Exam Sign.: ____________    Date: __________    Final Sign.: ____________    Date: __________", 11) +
      "</row>";

    xml += "</sheetData>" +
      '<mergeCells count="16">' +
      '<mergeCell ref="A1:S1"/>' +
      '<mergeCell ref="A2:S2"/>' +
      '<mergeCell ref="A3:N3"/>' +
      '<mergeCell ref="O3:S3"/>' +
      '<mergeCell ref="A4:G4"/>' +
      '<mergeCell ref="H4:S4"/>' +
      '<mergeCell ref="A5:A6"/>' +
      '<mergeCell ref="B5:B6"/>' +
      '<mergeCell ref="C5:C6"/>' +
      '<mergeCell ref="D5:D6"/>' +
      '<mergeCell ref="E5:N5"/>' +
      '<mergeCell ref="O5:O6"/>' +
      '<mergeCell ref="P5:P6"/>' +
      '<mergeCell ref="Q5:Q6"/>' +
      '<mergeCell ref="R5:R6"/>' +
      '<mergeCell ref="S5:S6"/>' +
      "</mergeCells>" +
      '<pageSetup paperSize="9" orientation="landscape" fitToWidth="1" fitToHeight="0"/>' +
      "</worksheet>";

    return xml;
  }

  function exportXlsx(bundles, settings) {
    const files = [
      { name: "[Content_Types].xml", content: xlsxContentTypes(bundles.length) },
      { name: "_rels/.rels", content: xlsxRootRels() },
      { name: "xl/workbook.xml", content: xlsxWorkbook(bundles) },
      { name: "xl/_rels/workbook.xml.rels", content: xlsxWorkbookRels(bundles.length) },
      { name: "xl/styles.xml", content: xlsxStyles() }
    ];
    bundles.forEach(function (b, idx) {
      files.push({
        name: "xl/worksheets/sheet" + (idx + 1) + ".xml",
        content: buildOfficialSheetXml(b.stats, settings)
      });
    });
    return createZip(files);
  }

  // ---------- REAL .XLSX IMPORTER ----------
  function parseSharedStrings(xmlText) {
    const strings = [];
    const siRe = /<(?:\w+:)?si(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?si>/g;
    let siMatch;
    while ((siMatch = siRe.exec(xmlText))) {
      const inner = siMatch[1];
      let combined = "";
      const tRe = /<(?:\w+:)?t(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?t>/g;
      let tMatch;
      while ((tMatch = tRe.exec(inner))) {
        combined += Core.xmlUnescape(tMatch[1]);
      }
      strings.push(combined);
    }
    return strings;
  }

  function parseWorksheetRows(xmlText, sharedStrings) {
    const rows = [];
    const rowRe = /<(?:\w+:)?row(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?row>/g;
    let rowMatch;
    while ((rowMatch = rowRe.exec(xmlText))) {
      const rowXml = rowMatch[1];
      const cellMap = {};
      let maxCol = -1;
      let fallbackCol = 0;

      const cellRe = /<(?:\w+:)?c\b([^>]*?)(?:\/>|>([\s\S]*?)<\/(?:\w+:)?c>)/g;
      let cMatch;
      while ((cMatch = cellRe.exec(rowXml))) {
        const attrs = parseAttrs(cMatch[1]);
        const inner = cMatch[2] || "";
        const colIdx = attrs.r ? colRefToIndex(attrs.r) : fallbackCol;
        fallbackCol = colIdx + 1;
        if (colIdx > maxCol) maxCol = colIdx;

        let val = "";
        if (attrs.t === "inlineStr") {
          const tRe = /<(?:\w+:)?t(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?t>/g;
          let tm;
          while ((tm = tRe.exec(inner))) val += Core.xmlUnescape(tm[1]);
        } else {
          const vm = /<(?:\w+:)?v(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?v>/.exec(inner);
          if (vm) {
            const rawV = Core.xmlUnescape(vm[1]).trim();
            if (attrs.t === "s") {
              const idx = parseInt(rawV, 10);
              val = (!Number.isNaN(idx) && sharedStrings[idx] !== undefined) ? sharedStrings[idx] : "";
            } else {
              val = rawV;
            }
          }
        }
        cellMap[colIdx] = val.trim();
      }

      if (maxCol >= 0) {
        const arr = [];
        let hasAny = false;
        for (let c = 0; c <= maxCol; c++) {
          const v = cellMap[c] || "";
          if (v !== "") hasAny = true;
          arr.push(v);
        }
        if (hasAny) rows.push(arr);
      }
    }
    return rows;
  }

  async function importXlsx(arrayBuffer) {
    const entries = await readZip(arrayBuffer);
    const sharedBytes = entries["xl/sharedstrings.xml"];
    const sharedStrings = sharedBytes ? parseSharedStrings(decoder.decode(sharedBytes)) : [];

    const sheetKeys = Object.keys(entries)
      .filter(function (k) { return k.startsWith("xl/worksheets/sheet") && k.endsWith(".xml"); })
      .sort();
    if (!sheetKeys.length) throw new Error("Invalid XLSX file: no worksheet found.");

    const sheetXml = decoder.decode(entries[sheetKeys[0]]);
    const tableRows = parseWorksheetRows(sheetXml, sharedStrings);
    return Core.rowsToRecords(tableRows);
  }

  // ---------- REAL .DOCX EXPORTER (Official Mark List Format) ----------
  function docxPara(text, bold, sizeHalfPts, colorHex, align, spaceAfter) {
    return "<w:p><w:pPr>" +
      (align ? '<w:jc w:val="' + align + '"/>' : "") +
      '<w:spacing w:after="' + (spaceAfter ?? 60) + '"/></w:pPr>' +
      "<w:r><w:rPr>" +
      '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Noto Sans Ethiopic"/>' +
      (bold ? "<w:b/>" : "") +
      '<w:color w:val="' + (colorHex || "000000") + '"/>' +
      '<w:sz w:val="' + (sizeHalfPts || 20) + '"/>' +
      '</w:rPr><w:t xml:space="preserve">' + Core.xmlEscape(text) + "</w:t></w:r></w:p>";
  }

  function docxCell(text, opts) {
    const o = opts || {};
    const pr =
      (o.gridSpan && o.gridSpan > 1 ? '<w:gridSpan w:val="' + o.gridSpan + '"/>' : "") +
      (o.vMerge ? '<w:vMerge' + (o.vMerge === "restart" ? ' w:val="restart"' : "") + "/>" : "") +
      (o.fill ? '<w:shd w:val="clear" w:fill="' + o.fill + '"/>' : "") +
      '<w:tcMar><w:top w:w="50" w:type="dxa"/><w:left w:w="55" w:type="dxa"/><w:bottom w:w="50" w:type="dxa"/><w:right w:w="55" w:type="dxa"/></w:tcMar>' +
      '<w:vAlign w:val="center"/>';
    return "<w:tc><w:tcPr>" + pr + "</w:tcPr>" +
      "<w:p><w:pPr>" +
      '<w:jc w:val="' + (o.align || "center") + '"/>' +
      '<w:spacing w:after="0"/></w:pPr>' +
      "<w:r><w:rPr>" +
      '<w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Noto Sans Ethiopic"/>' +
      (o.bold ? "<w:b/>" : "") +
      '<w:color w:val="' + (o.color || "000000") + '"/>' +
      '<w:sz w:val="' + (o.size || 15) + '"/>' +
      '</w:rPr><w:t xml:space="preserve">' + Core.xmlEscape(text) + "</w:t></w:r></w:p></w:tc>";
  }

  function exportDocx(stats, settings) {
    const tw = Core.totalWeight(settings);
    const caCount = Core.CA_SUB_COUNT;
    const school = (settings.schoolName || "SCHOOL NAME & CAMPUS").toUpperCase();
    const year = (settings.academicYear || "2026/27 ACADEMIC YEAR").toUpperCase();
    const sem = (settings.semester || "1st SEMESTER").toUpperCase();
    const title = (settings.reportTitle || "CONTINUOUS ASSESSMENT MARK LIST").toUpperCase();
    const subj = settings.subject || "__________________";
    const teacher = settings.teacherName || "______________________";
    const dept = settings.deptHeadName || "______________________";
    const director = settings.directorName || "______________________";

    const contentTypes = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Types xmlns="http://schemas.openxmlformats.org/package/2006/content-types">' +
      '<Default Extension="rels" ContentType="application/vnd.openxmlformats-package.relationships+xml"/>' +
      '<Default Extension="xml" ContentType="application/xml"/>' +
      '<Override PartName="/word/document.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.document.main+xml"/>' +
      '<Override PartName="/word/styles.xml" ContentType="application/vnd.openxmlformats-officedocument.wordprocessingml.styles+xml"/>' +
      "</Types>";

    const rootRels = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/officeDocument" Target="word/document.xml"/>' +
      "</Relationships>";

    const docRels = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<Relationships xmlns="http://schemas.openxmlformats.org/package/2006/relationships">' +
      '<Relationship Id="rId1" Type="http://schemas.openxmlformats.org/officeDocument/2006/relationships/styles" Target="styles.xml"/>' +
      "</Relationships>";

    const styles = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<w:styles xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main">' +
      '<w:docDefaults><w:rPrDefault><w:rPr><w:rFonts w:ascii="Arial" w:hAnsi="Arial" w:cs="Noto Sans Ethiopic"/><w:sz w:val="18"/></w:rPr></w:rPrDefault></w:docDefaults>' +
      "</w:styles>";

    let body = "";
    body += docxPara(school + "   " + year, true, 26, "0E5A4C", "center", 40);
    body += docxPara(sem + " " + title, true, 22, "141E1A", "center", 80);
    body += docxPara(
      "SUBJECT: " + subj + "        GRADE AND SECTION: " + stats.sec.name +
      "        MALE: " + stats.maleCount + "   FEMALE: " + stats.femaleCount + "   TOTAL: " + stats.totalStudents,
      true, 18, "141E1A", "left", 40
    );
    const avgSummary = stats.assessed > 0
      ? "AVG: " + Core.fmtPct(stats.avgPct) + "%  |  HIGH: " + Core.fmt(stats.high) + "  |  LOW: " + Core.fmt(stats.low) +
        "  |  <50%: " + stats.below50 + "  |  50–74.99%: " + stats.midBand + "  |  ≥75%: " + stats.above75
      : "Status: No scores entered yet";
    body += docxPara(avgSummary, false, 16, "475750", "left", 100);

    // Official Mark List Table (A4 Landscape)
    body += '<w:tbl><w:tblPr><w:tblW w:w="5000" w:type="pct"/>' +
      '<w:tblBorders>' +
      '<w:top w:val="single" w:sz="6" w:color="222222"/><w:left w:val="single" w:sz="6" w:color="222222"/>' +
      '<w:bottom w:val="single" w:sz="6" w:color="222222"/><w:right w:val="single" w:sz="6" w:color="222222"/>' +
      '<w:insideH w:val="single" w:sz="4" w:color="444444"/><w:insideV w:val="single" w:sz="4" w:color="444444"/>' +
      "</w:tblBorders></w:tblPr>";

    const hdrOpts = { bold: true, fill: "0E5A4C", color: "FFFFFF", size: 14 };
    // Header Row 1
    body += "<w:tr>" +
      docxCell("NO.", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("STUDENTS' NAME", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("AGE", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("SEX", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("TYPES OF CONTINUOUS ASSESSMENT", Object.assign({ gridSpan: caCount }, hdrOpts)) +
      docxCell("TOTAL CONT (" + settings.caWeight + "%)", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("MID (" + settings.midtermWeight + "%)", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("FINAL (" + settings.finalWeight + "%)", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("TOTAL (" + tw + "%)", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      docxCell("REMARK", Object.assign({ vMerge: "restart" }, hdrOpts)) +
      "</w:tr>";

    // Header Row 2 (10 sub-columns)
    body += "<w:tr>" +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts));
    for (let k = 0; k < caCount; k++) body += docxCell(String(k + 1), hdrOpts);
    body += docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      docxCell("", Object.assign({ vMerge: "continue" }, hdrOpts)) +
      "</w:tr>";

    const minRows = Math.max(stats.rows.length, 12);
    for (let i = 0; i < minRows; i++) {
      const r = stats.rows[i];
      const bg = r && r.band === "low" ? "FCEAE8" : (i % 2 === 1 ? "F7FAF8" : "FFFFFF");
      body += "<w:tr>";
      body += docxCell(String(i + 1), { fill: bg, size: 15 });
      if (r) {
        body += docxCell(r.student.fullName, { fill: bg, align: "left", size: 15 });
        body += docxCell(r.student.age || "", { fill: bg, size: 15 });
        body += docxCell(r.student.gender || "", { fill: bg, size: 15 });
        for (let k = 0; k < caCount; k++) {
          const v = r.caSubs && r.caSubs[k];
          body += docxCell(v !== null && v !== undefined && v !== "" ? Core.fmt(v) : "", { fill: bg, size: 14 });
        }
        body += docxCell(r.ca !== null ? Core.fmt(r.ca) : "", { fill: bg, bold: true, size: 15 });
        body += docxCell(r.mid !== null ? Core.fmt(r.mid) : "", { fill: bg, size: 15 });
        body += docxCell(r.fin !== null ? Core.fmt(r.fin) : "", { fill: bg, size: 15 });
        body += docxCell(r.hasAny ? Core.fmt(r.total) : "", { fill: bg, bold: true, size: 15 });
        body += docxCell(r.remark || "", { fill: bg, align: "left", size: 14 });
      } else {
        for (let c = 1; c < 19; c++) body += docxCell("", { fill: "FFFFFF", size: 14 });
      }
      body += "</w:tr>";
    }
    body += "</w:tbl>";

    // Signature lines
    body += docxPara("", false, 12, "000000", "left", 80);
    body += docxPara(
      "TEACHER'S NAME: " + teacher + "     SIGN: _______________     DEPT HEAD NAME & SIGN: " + dept + "     DATE: ____________",
      false, 18, "141E1A", "left", 60
    );
    body += docxPara(
      "Director's Name: " + director + "     Mid Exam Sign.: ____________     Date: __________     Final Sign.: ____________     Date: __________",
      false, 18, "141E1A", "left", 40
    );

    body += '<w:sectPr><w:pgSz w:w="16838" w:h="11906" w:orient="landscape"/>' +
      '<w:pgMar w:top="520" w:right="480" w:bottom="520" w:left="480"/></w:sectPr>';

    const docXml = '<?xml version="1.0" encoding="UTF-8" standalone="yes"?>' +
      '<w:document xmlns:w="http://schemas.openxmlformats.org/wordprocessingml/2006/main"><w:body>' +
      body + "</w:body></w:document>";

    return createZip([
      { name: "[Content_Types].xml", content: contentTypes },
      { name: "_rels/.rels", content: rootRels },
      { name: "word/_rels/document.xml.rels", content: docRels },
      { name: "word/styles.xml", content: styles },
      { name: "word/document.xml", content: docXml }
    ]);
  }

  // ---------- REAL .DOCX IMPORTER ----------
  function parseWordTables(xmlText) {
    const tables = [];
    const tblRe = /<(?:\w+:)?tbl\b[^>]*>([\s\S]*?)<\/(?:\w+:)?tbl>/g;
    let tblMatch;
    while ((tblMatch = tblRe.exec(xmlText))) {
      const rows = [];
      const trRe = /<(?:\w+:)?tr\b[^>]*>([\s\S]*?)<\/(?:\w+:)?tr>/g;
      let trMatch;
      while ((trMatch = trRe.exec(tblMatch[1]))) {
        const cells = [];
        const tcRe = /<(?:\w+:)?tc\b[^>]*>([\s\S]*?)<\/(?:\w+:)?tc>/g;
        let tcMatch;
        while ((tcMatch = tcRe.exec(trMatch[1]))) {
          const tcXml = tcMatch[1];
          // Check gridSpan so merged columns expand cleanly
          const spanMatch = /<(?:\w+:)?gridSpan\b[^>]*w:val="(\d+)"/.exec(tcXml);
          const span = spanMatch ? Math.max(1, parseInt(spanMatch[1], 10)) : 1;

          const parts = [];
          const tRe = /<(?:\w+:)?t(?:\s[^>]*)?>([\s\S]*?)<\/(?:\w+:)?t>/g;
          let tm;
          while ((tm = tRe.exec(tcXml))) {
            parts.push(Core.xmlUnescape(tm[1]));
          }
          cells.push(parts.join("").trim());
          for (let s = 1; s < span; s++) cells.push("");
        }
        if (cells.some(function (c) { return c !== ""; })) rows.push(cells);
      }
      if (rows.length) tables.push(rows);
    }
    return tables;
  }

  async function importDocx(arrayBuffer) {
    const entries = await readZip(arrayBuffer);
    const docBytes = entries["word/document.xml"];
    if (!docBytes) throw new Error("Invalid DOCX file: word/document.xml not found.");
    const tables = parseWordTables(decoder.decode(docBytes));
    tables.sort(function (a, b) { return b.length - a.length; });
    for (let i = 0; i < tables.length; i++) {
      const recs = Core.rowsToRecords(tables[i]);
      if (recs.length) return recs;
    }
    return [];
  }

  return {
    createZip,
    readZip,
    exportXlsx,
    importXlsx,
    exportDocx,
    importDocx
  };
});
