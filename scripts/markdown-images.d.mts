export class ImportFailure extends Error {}
export function importImages(source:string, authorization:string, directory?:string, folder?:string):Promise<string>
