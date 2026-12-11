/*
* This file is part of ***  M y C o R e  ***
* See http://www.mycore.de/ for details.
*
* MyCoRe is free software: you can redistribute it and/or modify
* it under the terms of the GNU General Public License as published by
* the Free Software Foundation, either version 3 of the License, or
* (at your option) any later version.
*
* MyCoRe is distributed in the hope that it will be useful,
* but WITHOUT ANY WARRANTY; without even the implied warranty of
* MERCHANTABILITY or FITNESS FOR A PARTICULAR PURPOSE.  See the
* GNU General Public License for more details.
*
* You should have received a copy of the GNU General Public License
* along with MyCoRe.  If not, see <http://www.gnu.org/licenses/>.
*/

export const fakeResponse = (body: unknown, status = 200, statusText = ''): Response => ({
  ok: status >= 200 && status < 300,
  status,
  statusText,
  json: () => (typeof body === 'string' ? Promise.reject(new SyntaxError(body)) : Promise.resolve(body)),
} as unknown as Response);

export const modalStub = {
  template: '<div><slot name="modal-header" :close="() => {}" /><slot />'
    + '<slot name="modal-footer" :cancel="() => {}" :close="() => {}" /></div>',
};

export const flush = (): Promise<void> => new Promise((resolve) => {
  setTimeout(resolve, 0);
});
