// Essential 5: the dropdown options for the report form. Have to keep these matching the
// backend enums or validation blows up - learned that the hard way.
export const CATEGORIES = [
  'UI/Frontend', 'API/Backend', 'Database', 'Authentication',
  'Performance', 'Security', 'Payments', 'Mobile', 'Other',
]
export const BROWSERS = ['Chrome', 'Firefox', 'Safari', 'Edge', 'Other / N/A']
export const DEVICES = ['Desktop', 'Laptop', 'Tablet', 'Mobile', 'Server']

// value goes over the wire, label is just for display
export const SEVERITIES = [
  { value: 'BLOCKER', label: 'Blocker' },
  { value: 'MAJOR', label: 'Major' },
  { value: 'MINOR', label: 'Minor' },
  { value: 'TRIVIAL', label: 'Trivial' },
]
export const FREQUENCIES = [
  { value: 'ALWAYS', label: 'Always' },
  { value: 'OFTEN', label: 'Often' },
  { value: 'SOMETIMES', label: 'Sometimes' },
  { value: 'RARELY', label: 'Rarely' },
]
export const STATUSES = [
  { value: 'NEW', label: 'New' },
  { value: 'TRIAGED', label: 'Triaged' },
  { value: 'IN_PROGRESS', label: 'In Progress' },
  { value: 'RESOLVED', label: 'Resolved' },
  { value: 'CLOSED', label: 'Closed' },
  { value: 'DUPLICATE', label: 'Duplicate' },
]
