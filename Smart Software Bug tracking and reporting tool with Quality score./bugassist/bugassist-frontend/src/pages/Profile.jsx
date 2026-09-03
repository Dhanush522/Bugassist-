import { useState } from 'react'
import { usersApi } from '../api/users'
import { apiError } from '../api/client'
import { useAuth } from '../context/AuthContext'
import { useToast } from '../context/ToastContext'
import { Avatar, RoleTag } from '../components/ui'
import { CATEGORIES } from '../constants'

// Extra: my own profile page - edit name/bio/experience, and (devs/testers only) pick
// skills. The skills feed the triage dev-suggestions, so it's worth setting.
export default function Profile() {
  const { user, updateUser } = useAuth()
  const { push } = useToast()

  const [name, setName] = useState(user.name || '')
  const [bio, setBio] = useState(user.bio || '')
  const [experience, setExperience] = useState(user.experience || '')
  const [skills, setSkills] = useState([...new Set(user.skills || [])])
  const [savingProfile, setSavingProfile] = useState(false)
  const [savingSkills, setSavingSkills] = useState(false)

  const isTech = user.role === 'DEVELOPER' || user.role === 'TESTER'

  const saveProfile = async () => {
    if (!name.trim()) { push('Name cannot be empty.', 'bad'); return }
    setSavingProfile(true)
    try {
      const updated = await usersApi.updateProfile({ name: name.trim(), bio, experience })
      updateUser({ ...user, ...updated })
      push('Profile updated.', 'ok')
    } catch (e) { push(apiError(e), 'bad') } finally { setSavingProfile(false) }
  }

  const toggleSkill = (s) =>
    setSkills((cur) => (cur.includes(s) ? cur.filter((x) => x !== s) : [...cur, s]))

  const saveSkills = async () => {
    setSavingSkills(true)
    try {
      const updated = await usersApi.updateSkills(skills)
      updateUser({ ...user, ...updated })
      push('Skills updated.', 'ok')
    } catch (e) { push(apiError(e), 'bad') } finally { setSavingSkills(false) }
  }

  return (
    <div style={{ maxWidth: 720, display: 'grid', gap: 18 }}>
      {/* top card - avatar, name, email, role. just display, nothing editable here */}
      <div className="card">
        <div style={{ display: 'flex', alignItems: 'center', gap: 14 }}>
          <Avatar user={user} size={56} />
          <div>
            <b style={{ fontSize: 18 }}>{user.name}</b>
            <div style={{ fontSize: 12.5, color: 'var(--faint)' }}>{user.email}</div>
            <div style={{ marginTop: 6, display: 'flex', alignItems: 'center', gap: 8 }}>
              <RoleTag role={user.role} />
              {user.specialty && <span className="chip" style={{ fontSize: 11 }}>{user.specialty}</span>}
            </div>
          </div>
        </div>
      </div>

      {/* name/bio/experience - has its own Save, kept separate from the skills card below */}
      <div className="card">
        <div className="sec-label">Your details</div>
        <div className="field">
          <label>Full name</label>
          <input className="inp" value={name} onChange={(e) => setName(e.target.value)} />
        </div>
        <div className="field">
          <label>Short bio</label>
          <textarea className="inp" rows={3} maxLength={1000} value={bio}
            onChange={(e) => setBio(e.target.value)}
            placeholder="A sentence or two about you." />
        </div>
        <div className="field">
          <label>Experience</label>
          <textarea className="inp" rows={3} maxLength={1000} value={experience}
            onChange={(e) => setExperience(e.target.value)}
            placeholder="Your background, years of experience, notable work…" />
        </div>
        <button className="btn pri" onClick={saveProfile} disabled={savingProfile}>
          {savingProfile ? 'Saving…' : 'Save profile'}
        </button>
      </div>

      {/* skills picker - only devs/testers see this, a reporter has no use for it */}
      {isTech && (
        <div className="card">
          <div className="sec-label">Skills</div>
          <div style={{ fontSize: 12.5, color: 'var(--faint)', marginBottom: 10 }}>
            Pick the areas you work in. These help admins assign the right bugs to you.
          </div>
          <div style={{ display: 'flex', flexWrap: 'wrap', gap: 8, marginBottom: 14 }}>
            {CATEGORIES.map((c) => {
              const on = skills.includes(c)
              return (
                <button key={c} onClick={() => toggleSkill(c)}
                  className="chip"
                  style={{
                    cursor: 'pointer', fontSize: 12,
                    background: on ? 'var(--accent)' : undefined,
                    color: on ? '#fff' : undefined,
                    borderColor: on ? 'var(--accent)' : undefined,
                  }}>
                  {on ? '✓ ' : ''}{c}
                </button>
              )
            })}
          </div>
          <button className="btn pri" onClick={saveSkills} disabled={savingSkills}>
            {savingSkills ? 'Saving…' : 'Save skills'}
          </button>
        </div>
      )}
    </div>
  )
}
