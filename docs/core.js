(function (root, factory) {
  const mod = factory();
  if (typeof module === "object" && module.exports) {
    module.exports = mod;
  }
  if (root) {
    root.AssessmentCore = mod;
  }
})(typeof globalThis !== "undefined" ? globalThis : this, function () {
  "use strict";

  const CA_SUB_COUNT = 10;
  const STORAGE_KEY = "student_assessment_web_v1";

  function defaultState() {
    return {
      settings: {
        schoolName: "",
        academicYear: "2026/27 ACADEMIC YEAR",
        semester: "1st SEMESTER",
        reportTitle: "CONTINUOUS ASSESSMENT MARK LIST",
        subject: "",
        teacherName: "",
        deptHeadName: "",
        directorName: "",
        lang: "en",
        caWeight: 25,
        midtermWeight: 10,
        finalWeight: 15,
        activeGradeId: 1,
        activeSectionId: 1,
        // Stored strictly in the user's browser localStorage (never committed to GitHub)
        aiMode: "gemini_key", // "gemini_key" | "proxy_url"
        aiModel: "gemini-3.8-flash",
        aiProxyUrl: ""
      },
      grades: [{ id: 1, name: "Grade 6" }],
      sections: [
        { id: 1, gradeId: 1, name: "6A" },
        { id: 2, gradeId: 1, name: "6B" },
        { id: 3, gradeId: 1, name: "6C" }
      ],
      students: [],
      marks: {}, // studentId -> { ca, mid, fin, remark, caSubs: [] }
      nextId: 10
    };
  }

  function totalWeight(settings) {
    return Number(settings.caWeight || 0) + Number(settings.midtermWeight || 0) + Number(settings.finalWeight || 0);
  }

  function fmt(n) {
    if (n === null || n === undefined || Number.isNaN(Number(n))) return "";
    const num = Number(n);
    return Number.isInteger(num) ? String(num) : num.toFixed(2).replace(/\.?0+$/, "");
  }

  function fmtPct(n) {
    if (n === null || n === undefined || Number.isNaN(Number(n))) return "0.0";
    return Number(n).toFixed(1);
  }

  function esc(s) {
    return String(s ?? "").replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;", "'": "&#39;" }[c];
    });
  }

  function xmlEscape(text) {
    return String(text ?? "")
      .replace(/[\u0000-\u0008\u000B\u000C\u000E-\u001F]/g, "")
      .replace(/&/g, "&amp;")
      .replace(/</g, "&lt;")
      .replace(/>/g, "&gt;")
      .replace(/"/g, "&quot;")
      .replace(/'/g, "&apos;");
  }

  function xmlUnescape(text) {
    return String(text ?? "").replace(/&(#x[0-9a-fA-F]+|#\d+|amp|lt|gt|quot|apos);/g, function (_, ent) {
      if (ent === "amp") return "&";
      if (ent === "lt") return "<";
      if (ent === "gt") return ">";
      if (ent === "quot") return "\"";
      if (ent === "apos") return "'";
      if (ent.startsWith("#x")) return String.fromCodePoint(parseInt(ent.slice(2), 16));
      if (ent.startsWith("#")) return String.fromCodePoint(parseInt(ent.slice(1), 10));
      return _;
    });
  }

  function csvEscape(v) {
    const s = String(v ?? "");
    return /[,"\r\n]/.test(s) ? "\"" + s.replace(/"/g, "\"\"") + "\"" : s;
  }

  function sumCaSubs(caSubs) {
    if (!Array.isArray(caSubs)) return null;
    let total = 0;
    let any = false;
    for (let i = 0; i < caSubs.length; i++) {
      const v = caSubs[i];
      if (v !== null && v !== undefined && v !== "" && !Number.isNaN(Number(v))) {
        total += Number(v);
        any = true;
      }
    }
    return any ? Math.round(total * 100) / 100 : null;
  }

  function computeRows(state, sectionId) {
    const tw = totalWeight(state.settings);
    const list = (state.students || [])
      .filter(function (s) { return s.sectionId === sectionId; })
      .sort(function (a, b) { return String(a.fullName || "").localeCompare(String(b.fullName || "")); })
      .map(function (s) {
        const m = (state.marks && state.marks[s.id]) || {};
        const caSubs = Array.isArray(m.caSubs)
          ? m.caSubs.slice(0, CA_SUB_COUNT).concat(Array(Math.max(0, CA_SUB_COUNT - m.caSubs.length)).fill(null))
          : Array(CA_SUB_COUNT).fill(null);
        const ca = m.ca !== undefined && m.ca !== "" ? m.ca : null;
        const mid = m.mid !== undefined && m.mid !== "" ? m.mid : null;
        const fin = m.fin !== undefined && m.fin !== "" ? m.fin : null;
        const remark = m.remark || "";
        const hasAny = ca !== null || mid !== null || fin !== null;
        const total = Math.round(((ca ?? 0) + (mid ?? 0) + (fin ?? 0)) * 100) / 100;
        const pct = hasAny && tw > 0 ? (total / tw) * 100 : 0;
        const band = !hasAny ? "none" : pct < 50 ? "low" : pct < 75 ? "mid" : "high";
        return { student: s, ca, mid, fin, remark, caSubs, hasAny, total, pct, band, rank: null };
      });

    // Competition ranking (1, 1, 3, ...) matching Android AssessmentCalculator
    const assessed = list.filter(function (r) { return r.hasAny; }).sort(function (a, b) { return b.total - a.total; });
    for (let i = 0; i < assessed.length; i++) {
      if (i > 0 && Math.abs(assessed[i - 1].total - assessed[i].total) < 1e-9) {
        assessed[i].rank = assessed[i - 1].rank;
      } else {
        assessed[i].rank = i + 1;
      }
    }
    return list;
  }

  function computeStats(state, sectionId) {
    const sec = state.sections.find(function (s) { return s.id === sectionId; }) || state.sections[0];
    const grade = state.grades.find(function (g) { return g.id === sec.gradeId; }) || state.grades[0];
    const rows = computeRows(state, sec.id);
    const assessed = rows.filter(function (r) { return r.hasAny; });
    const n = assessed.length;
    const maleCount = rows.filter(function (r) { return String(r.student.gender || "").toUpperCase() === "M"; }).length;
    const femaleCount = rows.filter(function (r) { return String(r.student.gender || "").toUpperCase() === "F"; }).length;
    const avgTotal = n ? assessed.reduce(function (a, r) { return a + r.total; }, 0) / n : 0;
    const avgPct = n ? assessed.reduce(function (a, r) { return a + r.pct; }, 0) / n : 0;
    const high = n ? Math.max.apply(null, assessed.map(function (r) { return r.total; })) : 0;
    const low = n ? Math.min.apply(null, assessed.map(function (r) { return r.total; })) : 0;
    const caVals = assessed.filter(function (r) { return r.ca !== null; }).map(function (r) { return r.ca; });
    const midVals = assessed.filter(function (r) { return r.mid !== null; }).map(function (r) { return r.mid; });
    const finVals = assessed.filter(function (r) { return r.fin !== null; }).map(function (r) { return r.fin; });
    const below50 = assessed.filter(function (r) { return r.band === "low"; }).length;
    const midBand = assessed.filter(function (r) { return r.band === "mid"; }).length;
    const above75 = assessed.filter(function (r) { return r.band === "high"; }).length;
    return {
      sec,
      grade,
      rows,
      totalStudents: rows.length,
      maleCount,
      femaleCount,
      assessed: n,
      avgTotal,
      avgPct,
      high,
      low,
      avgCa: caVals.length ? caVals.reduce(function (a, b) { return a + b; }, 0) / caVals.length : 0,
      avgMid: midVals.length ? midVals.reduce(function (a, b) { return a + b; }, 0) / midVals.length : 0,
      avgFin: finVals.length ? finVals.reduce(function (a, b) { return a + b; }, 0) / finVals.length : 0,
      below50,
      midBand,
      above75,
      below50Pct: n ? (below50 / n) * 100 : 0,
      midBandPct: n ? (midBand / n) * 100 : 0,
      above75Pct: n ? (above75 / n) * 100 : 0,
      passRate: n ? ((midBand + above75) / n) * 100 : 0
    };
  }

  /**
   * STRICTLY ANONYMOUS summary payload for Gemini AI.
   * Never includes student names, IDs, roll numbers, ages, or remarks.
   */
  function buildAnonymousAiSummary(state, sectionId) {
    const st = computeStats(state, sectionId);
    const s = state.settings;
    const tw = totalWeight(s);
    const lines = [
      "=== ANONYMOUS CLASS STATISTICS (NO PERSONAL DATA) ===",
      "Grade / Section: " + st.grade.name + " - " + st.sec.name,
      "Academic Year: " + (s.academicYear || "-") + " | Semester: " + (s.semester || "-"),
      "Subject: " + (s.subject || "General"),
      "Weights: CA=" + s.caWeight + ", Midterm=" + s.midtermWeight + ", Final=" + s.finalWeight + ", Total=" + tw,
      "Enrolled: " + st.totalStudents + " (Male: " + st.maleCount + ", Female: " + st.femaleCount + ") | Assessed: " + st.assessed
    ];
    if (st.assessed > 0) {
      lines.push("Class Average: " + fmt(st.avgTotal) + "/" + tw + " (" + fmtPct(st.avgPct) + "%)");
      lines.push("Highest: " + fmt(st.high) + "/" + tw + " | Lowest: " + fmt(st.low) + "/" + tw);
      lines.push(
        "Component Averages: CA=" + fmt(st.avgCa) + "/" + s.caWeight +
        ", Midterm=" + fmt(st.avgMid) + "/" + s.midtermWeight +
        ", Final=" + fmt(st.avgFin) + "/" + s.finalWeight
      );
      lines.push(
        "Performance Bands: <50%: " + st.below50 + " (" + fmtPct(st.below50Pct) + "%), " +
        "50-74.99%: " + st.midBand + " (" + fmtPct(st.midBandPct) + "%), " +
        ">=75%: " + st.above75 + " (" + fmtPct(st.above75Pct) + "%)"
      );
      lines.push("Pass Rate (>=50%): " + fmtPct(st.passRate) + "%");
    } else {
      lines.push("Scores Status: No marks entered yet for this section.");
    }
    lines.push("=== END ANONYMOUS SUMMARY ===");
    return lines.join("\n");
  }

  /**
   * Detects if a teacher accidentally typed an enrolled student's full name or first name into an AI prompt.
   */
  function detectStudentNameLeak(promptText, state, sectionId) {
    const low = String(promptText || "").toLowerCase();
    if (!low.trim()) return [];
    const students = sectionId
      ? (state.students || []).filter(function (s) { return s.sectionId === sectionId; })
      : (state.students || []);
    const hits = new Set();
    students.forEach(function (st) {
      const full = String(st.fullName || "").trim();
      if (full.length >= 3 && low.includes(full.toLowerCase())) {
        hits.add(full);
      } else {
        const parts = full.split(/\s+/);
        for (let i = 0; i < parts.length; i++) {
          const p = parts[i].trim();
          if (p.length >= 4 && !/^(sample|student)$/i.test(p) && new RegExp("\\b" + p.replace(/[.*+?^${}()|[\]\\]/g, "\\$&") + "\\b", "i").test(promptText)) {
            hits.add(p);
          }
        }
      }
      const code = String(st.code || "").trim();
      if (code.length >= 4 && low.includes(code.toLowerCase())) {
        hits.add(code);
      }
    });
    return Array.from(hits);
  }

  function redactStudentNames(promptText, matches) {
    let out = String(promptText || "");
    matches
      .slice()
      .sort(function (a, b) { return b.length - a.length; })
      .forEach(function (token) {
        const escaped = token.replace(/[.*+?^${}()|[\]\\]/g, "\\$&");
        out = out.replace(new RegExp(escaped, "gi"), "[Student]");
      });
    return out;
  }

  function normalizeHeader(raw) {
    return String(raw ?? "")
      .trim()
      .toLowerCase()
      .replace(/^\uFEFF/, "")
      .replace(/['’`]/g, "")
      .replace(/[()[\]/:._\-,]+/g, " ")
      .replace(/\s+/g, " ")
      .trim();
  }

  function parseScore(raw) {
    if (raw === null || raw === undefined) return null;
    const cleaned = String(raw).trim().replace(",", ".").replace("%", "");
    if (!cleaned || cleaned === "-" || cleaned.toLowerCase() === "n/a") return null;
    const num = Number(cleaned);
    return Number.isNaN(num) ? null : num;
  }

  function normalizeGender(raw) {
    const g = String(raw ?? "").trim().toLowerCase();
    if (g === "m" || g === "male" || g === "boy" || g === "ወ" || g === "ወንድ") return "M";
    if (g === "f" || g === "female" || g === "girl" || g === "ሴ" || g === "ሴት") return "F";
    return "";
  }

  function mapHeaderRow(cells) {
    let nameCol = -1;
    let codeCol = -1;
    let ageCol = -1;
    let genderCol = -1;
    let caCol = -1;
    let midCol = -1;
    let finCol = -1;
    let remarkCol = -1;
    let caSubStart = -1;
    const caSubCols = [];

    cells.forEach(function (raw, idx) {
      const h = normalizeHeader(raw);
      if (!h) return;

      if (nameCol < 0 && (
        h.includes("students name") || h.includes("student name") ||
        h === "name" || h === "full name" || h === "fullname" ||
        h.includes("የተማሪ ስም") || h === "ስም" || h.includes("ሙሉ ስም")
      )) {
        nameCol = idx;
      } else if (codeCol < 0 && (
        h.includes("student id") || h === "id" || h.includes("roll") ||
        h === "code" || h === "reg no" || h === "admission" ||
        h.includes("መታወቂያ") || h.includes("ኮድ")
      )) {
        codeCol = idx;
      } else if (ageCol < 0 && (h === "age" || h.includes("እድሜ"))) {
        ageCol = idx;
      } else if (genderCol < 0 && (h === "gender" || h === "sex" || h === "m f" || h === "ጾታ")) {
        genderCol = idx;
      } else if (/^(ca|cont)\s*\d+$/.test(h)) {
        caSubCols.push(idx);
      } else if (caSubStart < 0 && h.includes("types of continuous assessment")) {
        caSubStart = idx;
      } else if (caCol < 0 && (
        h.includes("total cont") || h === "totalcont" || h === "ca" || h.startsWith("ca ") ||
        h.includes("continuous") || h.includes("assessment") || h.includes("quiz") ||
        h.includes("assignment") || h.includes("ተከታታይ") || h.includes("ሲኤ")
      )) {
        caCol = idx;
      } else if (midCol < 0 && (
        h.includes("midterm") || h.includes("mid term") || h === "mid" || h.startsWith("mid ") ||
        h.includes("መካከለኛ") || h.includes("ሚድ")
      )) {
        midCol = idx;
      } else if (finCol < 0 && (
        h === "final" || h.startsWith("final ") || h.includes("final exam") ||
        h.includes("ማጠቃለያ") || h.includes("ፋይናል")
      )) {
        finCol = idx;
      } else if (remarkCol < 0 && (h.includes("remark") || h.includes("አስተያየት"))) {
        remarkCol = idx;
      }
    });

    if (nameCol < 0) return null;
    const others = [codeCol, ageCol, genderCol, caCol, midCol, finCol, remarkCol].filter(function (x) { return x >= 0; }).length;
    if (others === 0 && caSubCols.length === 0) return null;
    return { nameCol, codeCol, ageCol, genderCol, caCol, midCol, finCol, remarkCol, caSubCols, caSubStart };
  }

  function detectHeaderRow(rows) {
    const limit = Math.min(25, rows.length);
    for (let i = 0; i < limit; i++) {
      const row = rows[i];
      if (!row || row.length < 2) continue;
      const mapping = mapHeaderRow(row);
      if (mapping) {
        // Also peek at sub-row immediately below (e.g., Official Mark List puts blank/1..10 CA sub-headers below)
        if (mapping.caSubStart >= 0 && i + 1 < rows.length) {
          const nextRow = rows[i + 1] || [];
          const subVals = [];
          for (let c = mapping.caSubStart; c < Math.min(nextRow.length, mapping.caSubStart + CA_SUB_COUNT); c++) {
            subVals.push(c);
          }
          if (mapping.caCol < 0) {
            const lookRight = row.findIndex(function (cell, ci) {
              return ci >= mapping.caSubStart && normalizeHeader(cell).includes("total cont");
            });
            if (lookRight >= 0) mapping.caCol = lookRight;
          }
          mapping.caSubCols = subVals;
        }
        return { index: i, mapping };
      }
    }
    return null;
  }

  function rowsToRecords(rows) {
    if (!rows || !rows.length) return [];
    const detected = detectHeaderRow(rows);
    let startIndex = 0;
    let mapping;

    if (detected) {
      startIndex = detected.index + 1;
      mapping = detected.mapping;
    } else {
      const first = rows[0] || [];
      const col0Numeric = first.length >= 2 && /^[\d.\-]+$/.test(String(first[0] || "").trim());
      mapping = col0Numeric
        ? { nameCol: 1, codeCol: 0, ageCol: -1, genderCol: first.length >= 6 ? 2 : -1, caCol: first.length >= 6 ? 3 : 2, midCol: first.length >= 6 ? 4 : 3, finCol: first.length >= 6 ? 5 : 4, remarkCol: -1, caSubCols: [] }
        : { nameCol: 0, codeCol: -1, ageCol: -1, genderCol: -1, caCol: 1, midCol: 2, finCol: 3, remarkCol: -1, caSubCols: [] };
    }

    const summaryPrefixes = [
      "average", "class average", "highest", "lowest", "total", "pass rate",
      "summary", "grand total", "teacher's name", "teachers name", "teacher name",
      "director's name", "directors name", "dept head", "mid exam sign", "final sign",
      "male:", "female:", "subject:", "grade and section",
      "አማካይ", "ከፍተኛ", "ዝቅተኛ", "ድምር", "ጠቅላላ", "የመምህር", "ዳይሬክተር"
    ];

    const out = [];
    for (let i = startIndex; i < rows.length; i++) {
      const r = rows[i] || [];
      const name = String(r[mapping.nameCol] ?? "").trim();
      if (!name) continue;
      const nameLow = name.toLowerCase();
      const col0Low = String(r[0] ?? "").trim().toLowerCase();
      const codeLow = mapping.codeCol >= 0 ? String(r[mapping.codeCol] ?? "").trim().toLowerCase() : "";

      const isSummary = summaryPrefixes.some(function (p) {
        return nameLow.startsWith(p) || col0Low.startsWith(p) || (codeLow && codeLow.startsWith(p));
      });
      const isNumericOnly = /^[\d/.\-%\s]+$/.test(name);
      // Skip sub-header row (e.g., "1", "2", ... right below "TYPES OF CONTINUOUS ASSESSMENT")
      if (isSummary || isNumericOnly) continue;

      const caSubs = Array(CA_SUB_COUNT).fill(null);
      if (Array.isArray(mapping.caSubCols)) {
        mapping.caSubCols.slice(0, CA_SUB_COUNT).forEach(function (colIdx, k) {
          caSubs[k] = parseScore(r[colIdx]);
        });
      }
      let ca = mapping.caCol >= 0 ? parseScore(r[mapping.caCol]) : null;
      if (ca === null) {
        ca = sumCaSubs(caSubs);
      }

      out.push({
        fullName: name,
        studentCode: mapping.codeCol >= 0 ? String(r[mapping.codeCol] ?? "").trim() : "",
        age: mapping.ageCol >= 0 ? String(r[mapping.ageCol] ?? "").trim() : "",
        gender: mapping.genderCol >= 0 ? normalizeGender(r[mapping.genderCol]) : "",
        caScore: ca,
        midtermScore: mapping.midCol >= 0 ? parseScore(r[mapping.midCol]) : null,
        finalScore: mapping.finCol >= 0 ? parseScore(r[mapping.finCol]) : null,
        remark: mapping.remarkCol >= 0 ? String(r[mapping.remarkCol] ?? "").trim() : "",
        caSubs
      });
    }
    return out;
  }

  function parseCsvLines(text) {
    const clean = String(text || "").replace(/^\uFEFF/, "");
    const firstLine = clean.split(/\r?\n/, 1)[0] || "";
    const sep = (firstLine.split("\t").length > firstLine.split(",").length) ? "\t" : ",";
    const rows = [];
    let row = [];
    let cur = "";
    let inQuotes = false;

    for (let i = 0; i < clean.length; i++) {
      const c = clean[i];
      if (inQuotes) {
        if (c === "\"") {
          if (clean[i + 1] === "\"") {
            cur += "\"";
            i++;
          } else {
            inQuotes = false;
          }
        } else {
          cur += c;
        }
      } else {
        if (c === "\"") inQuotes = true;
        else if (c === sep) { row.push(cur.trim()); cur = ""; }
        else if (c === "\r") { /* skip */ }
        else if (c === "\n") {
          row.push(cur.trim());
          if (row.some(function (x) { return x !== ""; })) rows.push(row);
          row = [];
          cur = "";
        } else {
          cur += c;
        }
      }
    }
    row.push(cur.trim());
    if (row.some(function (x) { return x !== ""; })) rows.push(row);
    return rows;
  }

  function parseCsvRecords(text) {
    return rowsToRecords(parseCsvLines(text));
  }

  function buildCsvString(stats, settings) {
    const tw = totalWeight(settings);
    const subHeaders = Array.from({ length: CA_SUB_COUNT }, function (_, i) { return "CA" + (i + 1); });
    const header = ["NO.", "STUDENTS NAME", "AGE", "SEX"]
      .concat(subHeaders)
      .concat([
        "TOTAL CONT (" + settings.caWeight + "%)",
        "MID (" + settings.midtermWeight + "%)",
        "FINAL (" + settings.finalWeight + "%)",
        "TOTAL (" + tw + "%)",
        "REMARK"
      ]);
    const lines = [header.map(csvEscape).join(",")];
    stats.rows.forEach(function (r, idx) {
      const subs = Array.from({ length: CA_SUB_COUNT }, function (_, k) {
        const v = r.caSubs && r.caSubs[k];
        return v !== null && v !== undefined && v !== "" ? fmt(v) : "";
      });
      const row = [idx + 1, r.student.fullName, r.student.age || "", r.student.gender || ""]
        .concat(subs)
        .concat([
          r.ca !== null ? fmt(r.ca) : "",
          r.mid !== null ? fmt(r.mid) : "",
          r.fin !== null ? fmt(r.fin) : "",
          r.hasAny ? fmt(r.total) : "",
          r.remark || ""
        ]);
      lines.push(row.map(csvEscape).join(","));
    });
    if (stats.assessed > 0) {
      lines.push("");
      lines.push(["Class Average", stats.assessed + "/" + stats.totalStudents, fmt(stats.avgTotal), fmtPct(stats.avgPct) + "%"].map(csvEscape).join(","));
      lines.push(["Highest / Lowest", fmt(stats.high), fmt(stats.low)].map(csvEscape).join(","));
    }
    return "\uFEFF" + lines.join("\n");
  }

  return {
    CA_SUB_COUNT,
    STORAGE_KEY,
    defaultState,
    totalWeight,
    fmt,
    fmtPct,
    esc,
    xmlEscape,
    xmlUnescape,
    csvEscape,
    sumCaSubs,
    computeRows,
    computeStats,
    buildAnonymousAiSummary,
    detectStudentNameLeak,
    redactStudentNames,
    normalizeHeader,
    detectHeaderRow,
    rowsToRecords,
    parseScore,
    normalizeGender,
    parseCsvLines,
    parseCsvRecords,
    buildCsvString
  };
});
