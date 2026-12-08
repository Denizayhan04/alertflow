import { describe, expect, it } from 'vitest'
import { render, screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { HelpLabel } from './HelpLabel'

describe('HelpLabel (PRD 10 form yardımları)', () => {
  it('açıklama alana bağlı; "?" düğmesi klavyeyle açılıp kapanır', async () => {
    render(
      <>
        <HelpLabel htmlFor="wait" label="Bekleme (dk)" help="1 ile 60 dakika arası." />
        <input id="wait" aria-describedby="wait-help" />
      </>,
    )
    const input = screen.getByLabelText('Bekleme (dk)')
    expect(input).toHaveAccessibleDescription('1 ile 60 dakika arası.')
    const button = screen.getByRole('button', { name: 'Bekleme (dk) için yardım' })
    expect(screen.getByText('1 ile 60 dakika arası.')).not.toBeVisible()

    button.focus()
    await userEvent.keyboard('{Enter}')
    expect(button).toHaveAttribute('aria-expanded', 'true')
    expect(screen.getByText('1 ile 60 dakika arası.')).toBeVisible()
  })
})
