import skills from "../skills.json"

const rows = Object.values(skills)
const byId = new Map(rows.map((row) => [row.id, row]))

describe("skill upgrade chains", () => {
    it("never puts another skill below a purple penalty", () => {
        const penalties = rows.filter((row) => row.name_en.endsWith("×") || row.icon_id % 10 === 4)
        expect(penalties.length).toBeGreaterThan(0)
        expect(penalties.filter((row) => row.downgrade !== null).map((row) => row.name_en)).toEqual([])
    })

    // Global skill groups in ascending group_rate order: ×, ○, ◎, Gold.
    it.each([
        [200013, 200012, 200011, 200014],
        [200063, 200062, 200061, 200064],
        [200153, 200152, 200151, 200154],
        [200173, 200172, 200171, 200174],
        [200193, 200192, 200191, 200194],
    ])("links %i → %i → %i → %i in both directions", (cross, circle, double, gold) => {
        expect(byId.get(cross)).toMatchObject({ downgrade: null, upgrade: circle })
        expect(byId.get(circle)).toMatchObject({ downgrade: cross, upgrade: double })
        expect(byId.get(double)).toMatchObject({ downgrade: circle, upgrade: gold })
        expect(byId.get(gold)).toMatchObject({ downgrade: double, upgrade: null })
    })

    // The same order without a ×: ○, ◎, Gold.
    it.each([
        [200962, 200961, 200963],
        [201102, 201101, 201103],
        [201112, 201111, 201113],
        [201172, 201171, 201173],
        [201252, 201251, 201253],
        [201382, 201381, 201383],
        [201392, 201391, 201393],
        [201452, 201451, 201453],
    ])("links %i → %i → %i in both directions", (circle, double, gold) => {
        expect(byId.get(circle)).toMatchObject({ downgrade: null, upgrade: double })
        expect(byId.get(double)).toMatchObject({ downgrade: circle, upgrade: gold })
        expect(byId.get(gold)).toMatchObject({ downgrade: double, upgrade: null })
    })
})
