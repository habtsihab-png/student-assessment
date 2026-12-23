import test from "node:test";
import assert from "node:assert/strict";
import { createRequire } from "node:module";

const require = createRequire(import.meta.url);
const Core = require("./core.js");
const OOXML = require("./ooxml.js");

function makeSampleState() {
  const st = Core.defaultState();
  st.settings.schoolName = "TEST SCHOOL CAMPUS";
  st.settings.subject = "Music";
  st.settings.teacherName = "Teacher One";
  st.settings.deptHeadName = "Dept Head";
  st.settings.directorName = "Director One";
  st.students = [
    { id: 1, sectionId: 1, fullName: "ሰላም ተስፋዬ", code: "ID-101", age: "12", gender: "F" },
    { id: 2, sectionId: 1, fullName: "ዳዊት በቀለ", code: "ID-102", age: "12", gender: "M" },
    { id: 3, sectionId: 1, fullName: "Helen Girma", code: "ID-103", age: "11", gender: "F" },
    { id: 4, sectionId: 1, fullName: "Yonas Alemu", code: "ID-104", age: "12", gender: "M" },
    { id: 5, sectionId: 2, fullName: "Sample Student B1", code: "ID-201", age: "12", gender: "M" }
  ];
  st.marks = {
    1: { ca: 22, mid: 9, fin: 13, remark: "Excellent", caSubs: [2, 2, 3, 2, 2, 3, 2, 2, 2, 2] }, // 44/50 = 88% (high)
    2: { ca: 15, mid: 6, fin: 9, remark: "Good", caSubs: [1.5, 1.5, 2, 2, 1, 2, 1, 1, 1.5, 1.5] }, // 30/50 = 60% (mid)
    3: { ca: 10, mid: 4, fin: 6, remark: "Needs help", caSubs: [1, 1, 1, 1, 1, 1, 1, 1, 1, 1] }, // 20/50 = 40% (low)
    4: { ca: 22, mid: 9, fin: 13, remark: "Tied top", caSubs: [2, 2, 3, 2, 2, 3, 2, 2, 2, 2] }, // 44/50 = 88% (tie rank 1)
    5: { ca: 18, mid: 7, fin: 10, remark: "Section B", caSubs: Array(10).fill(null) } // 35/50 in 6B
  };
  return st;
}

test("1. Default seeding has Grade 6 (6A/6B/6C), weights 25/10/15=50, zero fake students", () => {
  const s = Core.defaultState();
  assert.equal(s.grades.length, 1);
  assert.equal(s.grades[0].name, "Grade 6");
  assert.deepEqual(s.sections.map((x) => x.name), ["6A", "6B", "6C"]);
  assert.equal(s.settings.caWeight, 25);
  assert.equal(s.settings.midtermWeight, 10);
  assert.equal(s.settings.finalWeight, 15);
  assert.equal(Core.totalWeight(s.settings), 50);
  assert.equal(s.students.length, 0);
});

test("2. Auto-total, CA 10 sub-column sum, percentage, and competition tie ranking", () => {
  const s = makeSampleState();
  const rows = Core.computeRows(s, 1);
  assert.equal(rows.length, 4);
  const selam = rows.find((r) => r.student.id === 1);
  const yonas = rows.find((r) => r.student.id === 4);
  const dawit = rows.find((r) => r.student.id === 2);
  const helen = rows.find((r) => r.student.id === 3);

  assert.equal(Core.sumCaSubs(selam.caSubs), 22);
  assert.equal(selam.total, 44);
  assert.equal(selam.pct, 88);
  assert.equal(selam.rank, 1);
  assert.equal(yonas.rank, 1); // tie at #1
  assert.equal(dawit.rank, 3); // skips #2
  assert.equal(helen.rank, 4);
});

test("3. Performance bands (<50%, 50-74.99%, >=75%, pass rate)", () => {
  const s = makeSampleState();
  const stats = Core.computeStats(s, 1);
  assert.equal(stats.assessed, 4);
  assert.equal(stats.above75, 2);
  assert.equal(stats.midBand, 1);
  assert.equal(stats.below50, 1);
  assert.equal(stats.high, 44);
  assert.equal(stats.low, 20);
  assert.equal(stats.passRate, 75);
});

test("4. Strict section isolation and Male/Female/Total counting", () => {
  const s = makeSampleState();
  const stA = Core.computeStats(s, 1);
  const stB = Core.computeStats(s, 2);
  const stC = Core.computeStats(s, 3);
  assert.equal(stA.totalStudents, 4);
  assert.equal(stA.maleCount, 2);
  assert.equal(stA.femaleCount, 2);
  assert.equal(stB.totalStudents, 1);
  assert.equal(stB.maleCount, 1);
  assert.equal(stB.femaleCount, 0);
  assert.equal(stC.totalStudents, 0);
});

test("5. Configurable assessment weights recalculate totals and bands", () => {
  const s = makeSampleState();
  s.settings.caWeight = 40;
  s.settings.midtermWeight = 20;
  s.settings.finalWeight = 40;
  assert.equal(Core.totalWeight(s.settings), 100);
  const stats = Core.computeStats(s, 1);
  assert.equal(stats.above75, 0);
  assert.equal(stats.below50, 4); // 44/100 < 50%
});

test("6. Strict AI anonymization strips ALL names, IDs, codes, ages, and remarks", () => {
  const s = makeSampleState();
  const payload = Core.buildAnonymousAiSummary(s, 1);
  for (const forbidden of ["ሰላም", "ተስፋዬ", "ዳዊት", "በቀለ", "Helen", "Girma", "Yonas", "Alemu", "ID-101", "ID-102", "Excellent", "Needs help"]) {
    assert.equal(payload.includes(forbidden), false, `Payload leaked PII: ${forbidden}`);
  }
  assert.ok(payload.includes("Enrolled: 4 (Male: 2, Female: 2)"));
  assert.ok(payload.includes("<50%: 1"));
  assert.ok(payload.includes("50-74.99%: 1"));
  assert.ok(payload.includes(">=75%: 2"));
});

test("7. Name-leak detector warns and redacts accidentally typed student names", () => {
  const s = makeSampleState();
  const leaks = Core.detectStudentNameLeak("How can I help Helen Girma and ID-101?", s, 1);
  assert.ok(leaks.length >= 2);
  const redacted = Core.redactStudentNames("How can I help Helen Girma and ID-101?", leaks);
  assert.equal(redacted.includes("Helen"), false);
  assert.equal(redacted.includes("ID-101"), false);
  assert.ok(redacted.includes("[Student]"));
});

test("8. CSV export & re-import round-trip preserves Amharic UTF-8 and skips footer rows", () => {
  const s = makeSampleState();
  const stats = Core.computeStats(s, 1);
  const csv = Core.buildCsvString(stats, s.settings);
  const imported = Core.parseCsvRecords(csv);
  assert.equal(imported.length, 4); // skips Class Average and Highest / Lowest rows
  const selam = imported.find((r) => r.fullName === "ሰላም ተስፋዬ");
  assert.ok(selam);
  assert.equal(selam.gender, "F");
  assert.equal(selam.age, "12");
  assert.equal(selam.caScore, 22);
  assert.equal(selam.midtermScore, 9);
  assert.equal(selam.finalScore, 13);
  assert.equal(selam.remark, "Excellent");
});

test("9. Real .xlsx OOXML multi-sheet export & re-import round-trip (valid ZIP + Amharic)", async () => {
  const s = makeSampleState();
  const bundles = s.sections.map((sec) => ({
    sheetName: sec.name,
    stats: Core.computeStats(s, sec.id)
  }));
  const xlsxBytes = OOXML.exportXlsx(bundles, s.settings);
  // Valid ZIP magic bytes PK\x03\x04
  assert.equal(xlsxBytes[0], 0x50);
  assert.equal(xlsxBytes[1], 0x4b);
  assert.equal(xlsxBytes[2], 0x03);
  assert.equal(xlsxBytes[3], 0x04);

  const zipEntries = await OOXML.readZip(xlsxBytes);
  assert.ok(zipEntries["xl/workbook.xml"]);
  assert.ok(zipEntries["xl/worksheets/sheet1.xml"]);
  assert.ok(zipEntries["xl/worksheets/sheet2.xml"]);
  assert.ok(zipEntries["xl/worksheets/sheet3.xml"]);

  const imported = await OOXML.importXlsx(xlsxBytes);
  assert.equal(imported.length, 4);
  const dawit = imported.find((r) => r.fullName === "ዳዊት በቀለ");
  assert.ok(dawit);
  assert.equal(dawit.gender, "M");
  assert.equal(dawit.caScore, 15);
  assert.equal(dawit.midtermScore, 6);
  assert.equal(dawit.finalScore, 9);
  assert.equal(dawit.remark, "Good");
});

test("10. Real .docx OOXML export & re-import round-trip (valid ZIP + Official Mark List)", async () => {
  const s = makeSampleState();
  const stats = Core.computeStats(s, 1);
  const docxBytes = OOXML.exportDocx(stats, s.settings);
  // Valid ZIP magic bytes PK\x03\x04
  assert.equal(docxBytes[0], 0x50);
  assert.equal(docxBytes[1], 0x4b);
  assert.equal(docxBytes[2], 0x03);
  assert.equal(docxBytes[3], 0x04);

  const zipEntries = await OOXML.readZip(docxBytes);
  assert.ok(zipEntries["word/document.xml"]);
  const docXml = new TextDecoder().decode(zipEntries["word/document.xml"]);
  assert.ok(docXml.includes("TYPES OF CONTINUOUS ASSESSMENT"));
  assert.ok(docXml.includes("TEACHER&apos;S NAME"));
  assert.ok(docXml.includes("Director&apos;s Name"));

  const imported = await OOXML.importDocx(docxBytes);
  assert.equal(imported.length, 4);
  const helen = imported.find((r) => r.fullName === "Helen Girma");
  assert.ok(helen);
  assert.equal(helen.gender, "F");
  assert.equal(helen.caScore, 10);
  assert.equal(helen.midtermScore, 4);
  assert.equal(helen.finalScore, 6);
  assert.equal(helen.remark, "Needs help");
});
