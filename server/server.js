import express from "express";
import cors from "cors";
import helmet from "helmet";
import { rateLimit } from "express-rate-limit";
import { GoogleGenAI } from "@google/genai";

const app = express();
app.set("trust proxy", 1);
const PORT = process.env.PORT || 3000;
const MODEL = process.env.GEMINI_MODEL || "gemini-3.5-flash-lite";

app.use(helmet());
app.use(cors());
app.use(express.json({ limit: "1mb" }));

app.use("/chat", rateLimit({
  windowMs: 60 * 1000,
  limit: 20,
  standardHeaders: "draft-8",
  legacyHeaders: false
}));

app.get("/", (req, res) => {
  res.json({
    name: "JARVIS AI",
    status: "online",
    service: "AI backend"
  });
});

app.get("/health", (req, res) => {
  res.json({ status: "ok" });
});

app.post("/chat", async (req, res) => {
  try {
    if (!process.env.GEMINI_API_KEY) {
      return res.status(503).json({
        error: "AI service is not configured yet."
      });
    }

    const message = String(req.body?.message || "").trim();

    if (!message || message.length > 8000) {
      return res.status(400).json({
        error: "Message missing or too long."
      });
    }

    const history = Array.isArray(req.body?.history)
      ? req.body.history.slice(-16)
      : [];

    const contents = history
      .filter(item =>
        item &&
        ["user", "model"].includes(item.role) &&
        typeof item.text === "string"
      )
      .map(item => ({
        role: item.role,
        parts: [{ text: item.text.slice(0, 8000) }]
      }));

    contents.push({
      role: "user",
      parts: [{ text: message }]
    });

    const ai = new GoogleGenAI({
      apiKey: process.env.GEMINI_API_KEY
    });

    const result = await ai.models.generateContent({
      model: MODEL,
      contents,
      config: {
        systemInstruction:
          "You are JARVIS, a capable, respectful personal AI assistant. " +
          "Understand Hindi, Roman Hindi and English. Reply naturally in " +
          "the language the user uses. Be concise but useful. Never claim " +
          "to have performed a phone action unless the Android app confirms it. " +
          "You are an AI assistant, not a human."
      }
    });

    const answer = result.text?.trim();

    if (!answer) {
      return res.status(502).json({
        error: "AI returned an empty response."
      });
    }

    res.json({
      reply: answer,
      model: MODEL
    });

  } catch (error) {
    console.error("JARVIS AI error:", error);
    res.status(500).json({
      error: "JARVIS could not process that request. Please try again."
    });
  }
});

app.listen(PORT, "0.0.0.0", () => {
  console.log(`JARVIS backend listening on port ${PORT}`);
});
