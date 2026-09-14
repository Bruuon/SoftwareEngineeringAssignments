describe('frontend test environment', () => {
    it('provides a browser-like DOM environment', () => {
        const element = document.createElement('div')
        element.textContent = 'eleme-lite'

        expect(element.textContent).toBe('eleme-lite')
    })
})