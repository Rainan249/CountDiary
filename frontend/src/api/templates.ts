import type {
  IdResult,
  RecurringTemplate,
  TemplatePayload,
  TemplateTriggerPayload,
  TemplateTriggerResult,
} from '@/types'
import { request } from './request'

export function listTemplates(): Promise<RecurringTemplate[]> {
  return request<RecurringTemplate[]>({ url: '/templates', method: 'get' })
}

export function createTemplate(payload: TemplatePayload): Promise<IdResult> {
  return request<IdResult>({ url: '/templates', method: 'post', data: payload })
}

export function updateTemplate(id: number, payload: TemplatePayload): Promise<null> {
  return request<null>({ url: `/templates/${id}`, method: 'put', data: payload })
}

export function deleteTemplate(id: number): Promise<null> {
  return request<null>({ url: `/templates/${id}`, method: 'delete' })
}

export function triggerTemplate(id: number, payload: TemplateTriggerPayload = {}): Promise<TemplateTriggerResult> {
  return request<TemplateTriggerResult>({ url: `/templates/${id}/trigger`, method: 'post', data: payload })
}

export const templateApi = {
  list: listTemplates,
  create: createTemplate,
  update: updateTemplate,
  remove: deleteTemplate,
  trigger: triggerTemplate,
}
