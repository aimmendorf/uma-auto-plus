import fs from "fs"
import path from "path"
import { decideStarAsk, finishedCareersInReport, STAR_ASK_AFTER_CAREERS, STAR_REPO_URL, type StarAskInput } from "../starAsk"

const base: StarAskInput = { careers: 3, answered: false, botActive: false, whatsNew: "clear" }

describe("decideStarAsk", () => {
    it("stays quiet with fewer than three finished careers", () => {
        expect(decideStarAsk({ ...base, careers: 0 })).toBe("none")
        expect(decideStarAsk({ ...base, careers: STAR_ASK_AFTER_CAREERS - 1 })).toBe("none")
    })

    it("shows at exactly three finished careers, and after more", () => {
        expect(decideStarAsk({ ...base, careers: 3 })).toBe("show")
        expect(decideStarAsk({ ...base, careers: 12 })).toBe("show")
    })

    it("waits while the bot is armed or running", () => {
        expect(decideStarAsk({ ...base, botActive: true })).toBe("wait")
    })

    it("does not count a bot that is active below the threshold as something to wait for", () => {
        expect(decideStarAsk({ ...base, careers: 2, botActive: true })).toBe("none")
    })

    it("waits until What's new is decided, and skips this app open when What's new was shown", () => {
        expect(decideStarAsk({ ...base, whatsNew: "pending" })).toBe("wait")
        expect(decideStarAsk({ ...base, whatsNew: "shown" })).toBe("none")
        expect(decideStarAsk({ ...base, whatsNew: "shown", botActive: true })).toBe("none")
    })

    it("shows again on a later open when What's new was shown only in an earlier one", () => {
        expect(decideStarAsk({ ...base, whatsNew: "clear" })).toBe("show")
    })

    it("never shows once answered", () => {
        expect(decideStarAsk({ ...base, answered: true })).toBe("none")
        expect(decideStarAsk({ ...base, answered: true, careers: 50 })).toBe("none")
    })

    it("shows again after an app closed with the ask open, because nothing was stored for it", () => {
        const stored = { careers: 3, answered: false }
        expect(decideStarAsk({ ...base, ...stored })).toBe("show")
        expect(decideStarAsk({ ...base, ...stored })).toBe("show")
    })
})

const run = (extra: Record<string, unknown> = {}) => ({ run: 1, resultCode: "TASK_RESULT_COMPLETE", scenario: "URA Finale", ...extra })
const report = (runs: unknown[], extra: Record<string, unknown> = {}) => ({ runEnding: true, report: { sessionId: "s1", runs, ...extra } })

describe("finishedCareersInReport", () => {
    it("counts completed careers that produced a career-end record", () => {
        expect(finishedCareersInReport(report([run({ run: 1 }), run({ run: 2, scenario: "Unity Cup" })]))).toEqual({ sessionId: "s1", finished: 2 })
    })

    it("reads the payload as JSON text too", () => {
        expect(finishedCareersInReport(JSON.stringify(report([run()])))).toEqual({ sessionId: "s1", finished: 1 })
    })

    it("does not count skipped, stopped, errored, breakpointed, lost-finish or non-career runs", () => {
        const runs = [
            run({ run: 1, resultCode: "TASK_RESULT_SKIPPED_BY_QUEUE" }),
            run({ run: 2, resultCode: "TASK_RESULT_MANUALLY_STOPPED" }),
            run({ run: 3, resultCode: "TASK_RESULT_UNHANDLED_EXCEPTION" }),
            run({ run: 4, resultCode: "TASK_RESULT_BREAKPOINT_REACHED" }),
            run({ run: 5, finishLost: true }),
            run({ run: 6, scenario: null }),
            run({ run: 7, scenario: "" }),
        ]
        expect(finishedCareersInReport(report(runs))).toEqual({ sessionId: "s1", finished: 0 })
    })

    it("does not count the last run when the career-end flow stopped before the game confirmed the Finish", () => {
        const payload = report([run({ run: 1 }), run({ run: 2 })], { kind: "SINGLE_RUN_ENDED", finalizeStopKey: "CAREER_NOT_FINISHED" })
        expect(finishedCareersInReport(payload)?.finished).toBe(1)
        expect(finishedCareersInReport(report([run({ run: 1 })], { finalizeStopKey: "CAREER_NOT_FINISHED" }))?.finished).toBe(0)
    })

    it("still counts a finished career when post-career Daily Extras stopped after reaching Home", () => {
        const payload = report([run({ run: 1 })], { kind: "SINGLE_RUN_ENDED", dailyExtrasStopKey: "PURCHASE_PROMPT" })
        expect(finishedCareersInReport(payload)?.finished).toBe(1)
    })

    it("does not count the last run of a session whose process ended while a career may still be in flight", () => {
        const payload = report([run({ run: 1 }), run({ run: 2 })], { kind: "PROCESS_ENDED" })
        expect(finishedCareersInReport(payload)?.finished).toBe(1)
        expect(finishedCareersInReport(report([run({ run: 1 })], { kind: "PROCESS_ENDED" }))?.finished).toBe(0)
        expect(finishedCareersInReport(report([run({ run: 1 })], { kind: "PROCESS_ENDED", careerInFlight: true }))?.finished).toBe(0)
    })

    it("counts the completed final run when the process ended after career finalization reached Home (e.g. Daily Extras kill)", () => {
        const payload = report([run({ run: 1 }), run({ run: 2 })], { kind: "PROCESS_ENDED", careerInFlight: false })
        expect(finishedCareersInReport(payload)?.finished).toBe(2)
        expect(finishedCareersInReport(report([run({ run: 1 })], { kind: "PROCESS_ENDED", careerInFlight: false }))?.finished).toBe(1)
    })

    it("counts a career the game ended early", () => {
        expect(finishedCareersInReport(report([run({ outcome: "FORCE_END" })]))?.finished).toBe(1)
    })

    it("counts one career per run number, and ignores a malformed run", () => {
        expect(finishedCareersInReport(report([run({ run: 1 }), run({ run: 1 }), run({ run: 0 }), run({ run: "2" }), null, "x"]))?.finished).toBe(1)
    })

    it("counts only this session's runs, not a resumed queue's earlier ones", () => {
        const payload = report([run({ run: 4 })], { earlier: { runs: [run({ run: 1 }), run({ run: 2 }), run({ run: 3 })] } })
        expect(finishedCareersInReport(payload)?.finished).toBe(1)
    })

    it("is null for anything that is not a run report", () => {
        expect(finishedCareersInReport(null)).toBeNull()
        expect(finishedCareersInReport("{not json")).toBeNull()
        expect(finishedCareersInReport({ runEnding: false, report: { sessionId: "s1", runs: [run()] } })).toBeNull()
        expect(finishedCareersInReport({ runEnding: true, report: { runs: [run()] } })).toBeNull()
        expect(finishedCareersInReport({ runEnding: true, report: { sessionId: "s1" } })).toBeNull()
    })
})

describe("StarAskDialog and Home wiring", () => {
    const repoRoot = path.join(__dirname, "..", "..", "..")
    const dialog = fs.readFileSync(path.join(repoRoot, "src/components/StarAskDialog/index.tsx"), "utf8")
    const home = fs.readFileSync(path.join(repoRoot, "src/pages/Home/index.tsx"), "utf8")

    it("points to the repository URL and marks the prompt answered on star tap or dismiss", () => {
        expect(STAR_REPO_URL).toBe("https://github.com/lhceist41/uma-auto-plus")
        expect(dialog).toContain("Linking.openURL(STAR_REPO_URL)")
        expect(dialog).toContain("onOpenChange={(next) => !next && onAnswer()}")
        expect(dialog).toContain("onDismiss={onAnswer}")
        expect(dialog).toContain("onPress={onAnswer}")
    })

    it("never opens StarAskDialog while the bot is armed or running", () => {
        expect(home).toContain("<StarAskDialog open={starAsk.open && !(armed || botRunning)} onAnswer={starAsk.answer} />")
    })
})

describe("README search visibility and five-scenario copy", () => {
    const readme = fs.readFileSync(path.join(__dirname, "..", "..", "..", "README.md"), "utf8").replace(/\r\n/g, "\n")

    it("opens with a concise search-snippet sentence naming the game, platforms, and open-source licence", () => {
        const lines = readme.split("\n")
        expect(lines.find((line) => line.startsWith("#"))).toMatch(/^# UMA Auto\+:/)
        const pCloseIdx = lines.indexOf("</p>", lines.findIndex((line) => line.includes("readme-loop.gif")))
        expect(pCloseIdx).toBeGreaterThan(0)
        const openingParagraph = lines
            .slice(pCloseIdx + 1)
            .find((line) => line.trim().length > 0)!
            .trim()
        const firstSentence = openingParagraph.split(/(?<=\.)\s+/)[0]
        const rendered = firstSentence.replace(/\[([^\]]+)\]\([^)]+\)/g, "$1")
        expect(rendered.length).toBeLessThanOrEqual(165)
        expect(rendered).toMatch(/Umamusume: Pretty Derby/i)
        expect(rendered).toMatch(/Android/i)
        expect(rendered).toMatch(/MuMu/i)
        expect(rendered).toMatch(/free/i)
        expect(rendered).toMatch(/open[- ]source/i)
        expect(rendered).not.toMatch(/\b\d+\.\d+\.\d+\b/)
    })

    it("names all five scenarios everywhere scenarios are listed and uses descriptive image alt texts", () => {
        expect(readme).not.toMatch(/\bfour scenarios\b/i)
        const imgs = [...readme.matchAll(/<img\b[^>]*>/g)].map((m) => m[0])
        expect(imgs.length).toBeGreaterThanOrEqual(2)
        for (const img of imgs) {
            const alt = img.match(/\balt="([^"]+)"/)?.[1] ?? ""
            expect(alt.length).toBeGreaterThanOrEqual(40)
            expect(alt).not.toBe("main screen")
        }
        const gifAlt = imgs.find((img) => img.includes("readme-loop.gif"))?.match(/\balt="([^"]+)"/)?.[1] ?? ""
        for (const scenario of ["URA Finale", "Unity Cup", "Trackblazer", "Grand Concert", "Grandmasters"]) {
            expect(gifAlt).toContain(scenario)
        }
        expect(readme).not.toMatch(/All five scenarios[^.\n]*run on these screens/i)
        const requirements = readme.slice(readme.indexOf("# Requirements"), readme.indexOf("# Instructions"))
        for (const scenario of ["URA Finale", "Unity Cup", "Trackblazer", "Grand Concert", "Grandmasters"]) {
            expect(requirements).toContain(scenario)
        }
    })

    it("includes a player FAQ covering core search questions and honest ban risk", () => {
        expect(readme).toContain("# FAQ")
        for (const q of ["Is there a bot for Umamusume?", "Does it work on MuMu", "Which scenarios does it play?", "Is it free?", "Can I get banned?"]) {
            expect(readme).toContain(q)
        }
        const faq = readme.slice(readme.indexOf("# FAQ"), readme.indexOf("# Documentation"))
        expect(faq).toMatch(/Grandmasters/)
        expect(faq).toMatch(/terms of use/i)
        expect(faq).toMatch(/account suspension/i)
        expect(faq).not.toMatch(/\b(?:safe from bans|undetectable|ban[- ]proof)\b/i)
        expect(readme).not.toMatch(/[\u2013\u2014]/)
    })
})
