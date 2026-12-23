(function (root, factory) {
  let core = null;
  if (typeof module === "object" && module.exports) {
    core = require("./core.js");
    module.exports = factory(core);
  }
  if (root) {
    root.AssessmentAI = factory(root.AssessmentCore || core);
  }
})(typeof globalThis !== "undefined" ? globalThis : this, function (Core) {
  "use strict";

  const AI_KEY_STORAGE = "student_assessment_ai_key_local_only";
  const PRIMARY_TIMEOUT_MS = 25000;
  const FALLBACK_TIMEOUT_MS = 35000;
  const FALLBACK_MODEL = "gemini-3.5-flash-lite";

  const SYSTEM_INSTRUCTION = [
    "You are an expert Ethiopian K-12 educator and classroom assessment analyst assisting a teacher inside the Student Assessment web app.",
    "Strict rules:",
    "1. PRIVACY: You ONLY ever analyze anonymous aggregate class statistics. If a user accidentally includes a student's name or personal identifier, politely ignore it and advise them to keep student names private on their phone.",
    "2. LANGUAGE: Reply clearly in Amharic (አማርኛ) if the user writes in Amharic or if Preferred Language is Amharic. Otherwise reply in clear, friendly English.",
    "3. STRUCTURE: Give concise, practical, bulleted teaching recommendations using real figures from the anonymous statistics block (averages, highest/lowest, <50%, 50-74.99%, >=75%, and CA vs Midterm vs Final component comparisons).",
    "4. TONE: Supportive, respectful, professional, suitable for reading aloud on a teacher's phone."
  ].join("\n");

  function getLocalApiKey() {
    try { return (localStorage.getItem(AI_KEY_STORAGE) || "").trim(); } catch { return ""; }
  }
  function setLocalApiKey(key) {
    try {
      const k = String(key || "").trim();
      if (k) localStorage.setItem(AI_KEY_STORAGE, k);
      else localStorage.removeItem(AI_KEY_STORAGE);
    } catch { /* ignore */ }
  }

  function isConfigured(settings) {
    if (settings.aiMode === "proxy_url") {
      return /^https?:\/\//i.test(String(settings.aiProxyUrl || "").trim());
    }
    return getLocalApiKey().length >= 10;
  }

  function isTransientStatus(status, message) {
    if (status === 429 || status === 503 || status === 504) return true;
    const low = String(message || "").toLowerCase();
    return ["unavailable", "overloaded", "high demand", "resource_exhausted", "quota", "rate limit", "deadline exceeded"]
      .some(function (p) { return low.includes(p); });
  }

  async function callGeminiDirect(modelName, apiKey, contextualPrompt, history, timeoutMs) {
    const controller = new AbortController();
    const timer = setTimeout(function () { controller.abort(); }, timeoutMs);
    try {
      const contents = [];
      (history || []).slice(-10).forEach(function (msg) {
        contents.push({
          role: msg.isUser ? "user" : "model",
          parts: [{ text: String(msg.text || "") }]
        });
      });
      contents.push({
        role: "user",
        parts: [{ text: contextualPrompt }]
      });

      const url = "https://generativelanguage.googleapis.com/v1beta/models/" +
        encodeURIComponent(modelName) + ":generateContent?key=" + encodeURIComponent(apiKey);

      const res = await fetch(url, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          systemInstruction: { parts: [{ text: SYSTEM_INSTRUCTION }] },
          contents: contents,
          generationConfig: {
            temperature: 0.5,
            maxOutputTokens: 1024
          }
        })
      });

      const data = await res.json().catch(function () { return {}; });
      if (!res.ok) {
        const msg = data?.error?.message || ("HTTP " + res.status);
        const err = new Error(msg);
        err.status = res.status;
        throw err;
      }

      const text = (data?.candidates?.[0]?.content?.parts || [])
        .map(function (p) { return p.text || ""; })
        .join("")
        .trim();

      if (!text) throw new Error("Empty response from Gemini API.");
      return { text, modelUsed: modelName };
    } finally {
      clearTimeout(timer);
    }
  }

  async function callProxyEndpoint(proxyUrl, contextualPrompt, anonymousSummary, lang, history, timeoutMs) {
    const controller = new AbortController();
    const timer = setTimeout(function () { controller.abort(); }, timeoutMs);
    try {
      const res = await fetch(proxyUrl, {
        method: "POST",
        headers: { "Content-Type": "application/json" },
        signal: controller.signal,
        body: JSON.stringify({
          systemInstruction: SYSTEM_INSTRUCTION,
          prompt: contextualPrompt,
          anonymousSummary: anonymousSummary,
          preferredLanguage: lang === "am" ? "am" : "en",
          history: (history || []).slice(-10).map(function (m) {
            return { role: m.isUser ? "user" : "model", text: String(m.text || "") };
          })
        })
      });
      const data = await res.json().catch(function () { return {}; });
      if (!res.ok) {
        throw new Error(data?.error?.message || data?.error || ("Proxy HTTP " + res.status));
      }
      const text = data.text || data.reply || data?.candidates?.[0]?.content?.parts?.[0]?.text || "";
      if (!text) throw new Error("Empty response from proxy endpoint.");
      return { text: String(text).trim(), modelUsed: "firebase-proxy" };
    } finally {
      clearTimeout(timer);
    }
  }

  /**
   * Sends ONLY the user's question + strictly anonymous class statistics.
   * Mirrors Android GeminiAssistantService failover (primary -> gemini-3.5-flash-lite).
   */
  async function sendAnonymousQuestion(opts) {
    if (typeof navigator !== "undefined" && navigator.onLine === false) {
      throw new Error("OFFLINE");
    }

    const settings = opts.settings || {};
    const anonymousSummary = opts.anonymousSummary || "";
    const langHint = settings.lang === "am" ? "Amharic (አማርኛ)" : "English";
    const contextualPrompt =
      "Preferred Language: " + langHint + "\n" +
      anonymousSummary + "\n\n" +
      "Teacher's Question: " + String(opts.question || "").trim();

    if (settings.aiMode === "proxy_url") {
      const proxyUrl = String(settings.aiProxyUrl || "").trim();
      if (!/^https?:\/\//i.test(proxyUrl)) {
        throw new Error("NOT_CONFIGURED");
      }
      return await callProxyEndpoint(proxyUrl, contextualPrompt, anonymousSummary, settings.lang, opts.history, PRIMARY_TIMEOUT_MS);
    }

    const apiKey = getLocalApiKey();
    if (apiKey.length < 10) {
      throw new Error("NOT_CONFIGURED");
    }

    const primaryModel = String(settings.aiModel || "gemini-3.8-flash").trim() || "gemini-3.8-flash";
    try {
      return await callGeminiDirect(primaryModel, apiKey, contextualPrompt, opts.history, PRIMARY_TIMEOUT_MS);
    } catch (err) {
      const isAbort = err && err.name === "AbortError";
      if ((isAbort || isTransientStatus(err.status, err.message)) && primaryModel !== FALLBACK_MODEL) {
        return await callGeminiDirect(FALLBACK_MODEL, apiKey, contextualPrompt, opts.history, FALLBACK_TIMEOUT_MS);
      }
      throw err;
    }
  }

  // ---------- Browser Voice Input (SpeechRecognition) & Read-Aloud (TTS) ----------
  function hasSpeechRecognition() {
    if (typeof window === "undefined") return false;
    return !!(window.SpeechRecognition || window.webkitSpeechRecognition);
  }

  function createVoiceRecognizer(langCode, callbacks) {
    if (!hasSpeechRecognition()) return null;
    const SR = window.SpeechRecognition || window.webkitSpeechRecognition;
    const rec = new SR();
    rec.lang = langCode === "am" ? "am-ET" : "en-US";
    rec.interimResults = true;
    rec.continuous = false;
    rec.maxAlternatives = 1;

    rec.onresult = function (event) {
      let transcript = "";
      for (let i = 0; i < event.results.length; i++) {
        transcript += event.results[i][0].transcript;
      }
      callbacks.onResult && callbacks.onResult(transcript, event.results[event.results.length - 1].isFinal);
    };
    rec.onerror = function (event) {
      callbacks.onError && callbacks.onError(event.error || "speech_error");
    };
    rec.onend = function () {
      callbacks.onEnd && callbacks.onEnd();
    };
    return rec;
  }

  function hasSpeechSynthesis() {
    return typeof window !== "undefined" && "speechSynthesis" in window;
  }

  function speakText(text, langCode, onEnd) {
    if (!hasSpeechSynthesis()) {
      onEnd && onEnd(false);
      return false;
    }
    window.speechSynthesis.cancel();
    // Strip markdown characters for clean speech output
    const clean = String(text || "")
      .replace(/[*_`#>]/g, "")
      .replace(/•/g, ", ")
      .replace(/\s+/g, " ")
      .trim();
    if (!clean) { onEnd && onEnd(false); return false; }

    const utter = new SpeechSynthesisUtterance(clean);
    const targetPrefix = langCode === "am" ? "am" : "en";
    utter.lang = langCode === "am" ? "am-ET" : "en-US";
    const voices = window.speechSynthesis.getVoices() || [];
    const match = voices.find(function (v) { return (v.lang || "").toLowerCase().startsWith(targetPrefix); });
    if (match) utter.voice = match;
    utter.rate = 0.98;
    utter.onend = function () { onEnd && onEnd(true); };
    utter.onerror = function () { onEnd && onEnd(false); };
    window.speechSynthesis.speak(utter);
    return true;
  }

  function stopSpeaking() {
    if (hasSpeechSynthesis()) window.speechSynthesis.cancel();
  }

  return {
    AI_KEY_STORAGE,
    FALLBACK_MODEL,
    SYSTEM_INSTRUCTION,
    getLocalApiKey,
    setLocalApiKey,
    isConfigured,
    sendAnonymousQuestion,
    hasSpeechRecognition,
    createVoiceRecognizer,
    hasSpeechSynthesis,
    speakText,
    stopSpeaking
  };
});
